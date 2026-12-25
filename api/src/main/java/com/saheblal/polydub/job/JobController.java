package com.saheblal.polydub.job;

import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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
    @GetMapping public Page<JobResponse> list(Pageable pageable) { return service.list(pageable); }
}
