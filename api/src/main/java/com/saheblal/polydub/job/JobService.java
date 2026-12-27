package com.saheblal.polydub.job;

import com.saheblal.polydub.auth.User;
import com.saheblal.polydub.auth.UserRepository;
import com.saheblal.polydub.worker.WorkerClient;
import com.saheblal.polydub.worker.WorkerDownload;
import com.saheblal.polydub.worker.WorkerRejectedException;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class JobService {

    private final JobRepository repository;
    private final WorkerClient worker;
    private final UserRepository users;

    public JobService(JobRepository repository, WorkerClient worker, UserRepository users) {
        this.repository = repository;
        this.worker = worker;
        this.users = users;
    }

    public JobResponse create(JobRequest request) {
        Job job =
                new Job(
                        UUID.randomUUID(),
                        request.sourceUrl(),
                        String.join(",", request.languages()),
                        request.numSpeakers(),
                        request.startSeconds(),
                        request.endSeconds());
        job.setUser(currentUser());
        return JobResponse.from(repository.save(job));
    }

    public JobResponse get(UUID id) {
        return repository
                .findByIdAndUser(id, currentUser())
                .map(JobResponse::from)
                .orElseThrow(() -> new JobNotFoundException(id));
    }

    public Job find(UUID id) {
        return repository
                .findByIdAndUser(id, currentUser())
                .orElseThrow(() -> new JobNotFoundException(id));
    }

    public WorkerDownload openOutput(Job job, String language) {
        return worker.openOutput(job.getWorkerJobId(), language);
    }

    public List<String> availableOutputs(Job job) {
        if (job.getStatus() != JobStatus.DONE) throw new JobOutputNotReadyException();
        if (job.getWorkerJobId() == null) return List.of();
        try {
            return worker.availableOutputs(job.getWorkerJobId());
        } catch (WorkerRejectedException ex) {
            return List.of();
        }
    }

    public JobPageResponse list(int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        Page<JobResponse> result =
                repository
                        .findByUser(
                                currentUser(),
                                PageRequest.of(
                                        Math.max(page, 0),
                                        safeSize,
                                        Sort.by(Sort.Direction.DESC, "createdAt")))
                        .map(JobResponse::from);
        return new JobPageResponse(
                result.getContent(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    private User currentUser() {
        return users.findByEmailIgnoreCase(
                        SecurityContextHolder.getContext().getAuthentication().getName())
                .orElseThrow();
    }
}
