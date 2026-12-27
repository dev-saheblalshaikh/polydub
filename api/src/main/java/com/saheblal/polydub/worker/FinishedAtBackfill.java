package com.saheblal.polydub.worker;

import com.saheblal.polydub.job.Job;
import com.saheblal.polydub.job.JobRepository;
import com.saheblal.polydub.job.JobStatus;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class FinishedAtBackfill implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(FinishedAtBackfill.class);
    private final JobRepository repository;
    private final WorkerClient worker;

    public FinishedAtBackfill(JobRepository repository, WorkerClient worker) {
        this.repository = repository;
        this.worker = worker;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (Job job :
                repository.findByStatusInAndFinishedAtIsNullAndWorkerJobIdIsNotNull(
                        List.of(JobStatus.DONE, JobStatus.FAILED))) {
            try {
                WorkerStatus status = worker.status(job.getWorkerJobId());
                if (status.finishedAt() == null) {
                    log.warn("Worker returned no finished_at for job {}", job.getId());
                    continue;
                }
                job.setFinishedAt(status.finishedAt());
                repository.save(job);
            } catch (RuntimeException ex) {
                log.warn(
                        "Could not backfill finished_at for job {}: {}",
                        job.getId(),
                        ex.getMessage());
            }
        }
    }
}
