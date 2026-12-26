package com.saheblal.polydub.job;

import java.io.OutputStream;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.saheblal.polydub.worker.WorkerClient;

@Service
public class JobService {

    private final JobRepository repository;
    private final WorkerClient worker;

    public JobService(JobRepository repository, WorkerClient worker) {
        this.repository = repository;
        this.worker = worker;
    }

    public JobResponse create(JobRequest request) {
        return JobResponse.from(repository.save(new Job(UUID.randomUUID(), request.sourceUrl(),
                String.join(",", request.languages()), request.numSpeakers())));
    }

    public JobResponse get(UUID id) {
        return repository.findById(id).map(JobResponse::from).orElseThrow(() -> new JobNotFoundException(id));
    }

    public Job find(UUID id) {
        return repository.findById(id).orElseThrow(() -> new JobNotFoundException(id));
    }

    public void streamOutput(Job job, String language, OutputStream output) {
        worker.streamOutput(job.getWorkerJobId(), language, output);
    }

    public void checkOutput(Job job, String language) {
        worker.checkOutput(job.getWorkerJobId(), language);
    }

    public JobPageResponse list(int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        Page<JobResponse> result = repository
                .findAll(PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.DESC, "createdAt")))
                .map(JobResponse::from);
        return new JobPageResponse(result.getContent(), result.getNumber(), result.getSize(), result.getTotalElements(),
                result.getTotalPages());
    }
}
