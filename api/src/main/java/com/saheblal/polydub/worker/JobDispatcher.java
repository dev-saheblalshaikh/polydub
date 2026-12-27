package com.saheblal.polydub.worker;

import com.saheblal.polydub.job.Job;
import com.saheblal.polydub.job.JobRepository;
import com.saheblal.polydub.job.JobStatus;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        name = "polydub.dispatch.enabled",
        havingValue = "true",
        matchIfMissing = true)
public class JobDispatcher {

    private static final Logger log = LoggerFactory.getLogger(JobDispatcher.class);
    private final JobRepository repository;
    private final WorkerClient worker;

    public JobDispatcher(JobRepository repository, WorkerClient worker) {
        this.repository = repository;
        this.worker = worker;
    }

    @Scheduled(fixedDelayString = "${polydub.dispatch.fixed-delay}")
    public void dispatch() {
        for (Job job : repository.findByStatusOrderByCreatedAtAsc(JobStatus.QUEUED)) {
            submit(job);
        }
        for (Job job : repository.findByStatusOrderByCreatedAtAsc(JobStatus.RUNNING)) {
            poll(job);
        }
    }

    private void submit(Job job) {
        try {
            String workerId = worker.submit(job);
            job.setWorkerJobId(workerId);
            job.setStatus(JobStatus.RUNNING);
            job.setError(null);
            repository.save(job);
        } catch (WorkerRejectedException | WorkerSubmissionUnknownException ex) {
            fail(job, ex);
        } catch (WorkerUnavailableException ex) {
            warn(job, ex);
        }
    }

    private void poll(Job job) {
        try {
            WorkerStatus status = worker.status(job.getWorkerJobId());
            if ("DONE".equals(status.status())) {
                job.setStatus(JobStatus.DONE);
                job.setProgress(100);
                job.setStage("done");
                job.setError(null);
                job.setFinishedAt(
                        status.finishedAt() == null ? Instant.now() : status.finishedAt());
                repository.save(job);
            } else if ("FAILED".equals(status.status())) {
                job.setStatus(JobStatus.FAILED);
                job.setError(truncate(status.error()));
                if (status.progress() != null) job.setProgress(status.progress());
                if (status.stage() != null) job.setStage(status.stage());
                job.setFinishedAt(
                        status.finishedAt() == null ? Instant.now() : status.finishedAt());
                repository.save(job);
            } else {
                job.setProgress(status.progress());
                job.setStage(status.stage());
                repository.save(job);
            }
        } catch (WorkerRejectedException ex) {
            fail(job, ex);
        } catch (WorkerUnavailableException ex) {
            warn(job, ex);
        }
    }

    private void fail(Job job, RuntimeException ex) {
        warn(job, ex);
        job.setStatus(JobStatus.FAILED);
        job.setError(truncate(ex.getMessage()));
        job.setFinishedAt(Instant.now());
        repository.save(job);
    }

    private void warn(Job job, RuntimeException ex) {
        log.warn("Worker error for job {}: {}", job.getId(), ex.getMessage());
    }

    private String truncate(String value) {
        return value == null ? "Worker failed" : value.substring(0, Math.min(2000, value.length()));
    }
}
