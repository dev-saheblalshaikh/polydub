package com.saheblal.polydub.job;

import jakarta.validation.Valid;
import com.saheblal.polydub.worker.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/jobs")
public class JobController {
    private final JobService service;
    public JobController(JobService service) { this.service = service; }
    @PostMapping @ResponseStatus(HttpStatus.CREATED) public JobResponse create(@Valid @RequestBody JobRequest request) { return service.create(request); }
    @GetMapping("/{id}") public JobResponse get(@PathVariable UUID id) { return service.get(id); }
    @GetMapping public JobPageResponse list(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) { return service.list(page, size); }
    @GetMapping("/{id}/output/{lang}")
    public ResponseEntity<StreamingResponseBody> output(@PathVariable UUID id, @PathVariable String lang) {
        Job job = service.find(id);
        if (!java.util.Arrays.asList(job.getLanguages().split(",")).contains(lang)) throw new JobOutputNotFoundException();
        if (job.getStatus() != JobStatus.DONE) throw new JobOutputNotReadyException();
        StreamingResponseBody body = out -> service.streamOutput(job, lang, out);
        return ResponseEntity.ok().contentType(org.springframework.http.MediaType.valueOf("video/mp4")).body(body);
    }
}
