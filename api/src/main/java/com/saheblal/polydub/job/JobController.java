package com.saheblal.polydub.job;

import com.saheblal.polydub.worker.WorkerDownload;
import jakarta.validation.Valid;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@RestController
@RequestMapping("/api/jobs")
public class JobController {

    private final JobService service;

    public JobController(JobService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JobResponse create(@Valid @RequestBody JobRequest request) {
        return service.create(request);
    }

    @GetMapping("/{id}")
    public JobResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @GetMapping("/{id}/outputs")
    public Map<String, List<String>> outputs(@PathVariable UUID id) {
        Job job = service.find(id);
        return Map.of("available", service.availableOutputs(job));
    }

    @GetMapping
    public JobPageResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.list(page, size);
    }

    @GetMapping("/{id}/output/{lang}")
    public ResponseEntity<StreamingResponseBody> output(
            @PathVariable UUID id, @PathVariable String lang) {
        Job job = service.find(id);
        if (!java.util.Arrays.asList(job.getLanguages().split(",")).contains(lang)) {
            throw new JobOutputNotFoundException();
        }
        if (job.getStatus() != JobStatus.DONE) {
            throw new JobOutputNotReadyException();
        }
        WorkerDownload download = service.openOutput(job, lang);
        StreamingResponseBody body =
                out -> {
                    try (download;
                            InputStream input = download.body()) {
                        input.transferTo(out);
                    }
                };
        ResponseEntity.BodyBuilder response =
                ResponseEntity.ok()
                        .contentType(org.springframework.http.MediaType.valueOf("video/mp4"));
        long length = download.headers().getContentLength();
        if (length >= 0) response.contentLength(length);
        return response.body(body);
    }
}
