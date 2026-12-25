package com.saheblal.polydub.job;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import java.util.UUID;

@Service
public class JobService {
    private final JobRepository repository;
    public JobService(JobRepository repository) { this.repository = repository; }
    public JobResponse create(JobRequest request) {
        return JobResponse.from(repository.save(new Job(UUID.randomUUID(), request.sourceUrl(), String.join(",", request.languages()), request.numSpeakers())));
    }
    public JobResponse get(UUID id) { return repository.findById(id).map(JobResponse::from).orElseThrow(() -> new JobNotFoundException(id)); }
    public Page<JobResponse> list(Pageable pageable) { return repository.findAll(pageable).map(JobResponse::from); }
}
