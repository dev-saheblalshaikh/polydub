package com.saheblal.polydub.worker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.saheblal.polydub.job.Job;
import com.saheblal.polydub.job.JobRepository;
import com.saheblal.polydub.job.JobStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobDispatcherTest {
    @Mock JobRepository repository;
    @Mock WorkerClient worker;

    @Test
    void queuedJobBecomesRunning() {
        Job job = job(JobStatus.QUEUED);
        String workerId = "0123456789abcdef0123456789abcdef";
        when(repository.findByStatusOrderByCreatedAtAsc(JobStatus.QUEUED)).thenReturn(List.of(job));
        when(repository.findByStatusOrderByCreatedAtAsc(JobStatus.RUNNING)).thenReturn(List.of());
        when(worker.submit(job)).thenReturn(workerId);
        new JobDispatcher(repository, worker).dispatch();
        assertEquals(JobStatus.RUNNING, job.getStatus());
        assertEquals(workerId, job.getWorkerJobId());
        verify(repository).save(job);
    }

    @Test
    void runningJobPollsToDoneOrFailed() {
        Job done = job(JobStatus.RUNNING);
        done.setWorkerJobId("0123456789abcdef0123456789abcdef");
        Job failed = job(JobStatus.RUNNING);
        failed.setWorkerJobId("fedcba9876543210fedcba9876543210");
        when(repository.findByStatusOrderByCreatedAtAsc(JobStatus.QUEUED)).thenReturn(List.of());
        when(repository.findByStatusOrderByCreatedAtAsc(JobStatus.RUNNING))
                .thenReturn(List.of(done, failed));
        when(worker.status(done.getWorkerJobId())).thenReturn(new WorkerStatus("DONE", null));
        when(worker.status(failed.getWorkerJobId())).thenReturn(new WorkerStatus("FAILED", "bad"));
        new JobDispatcher(repository, worker).dispatch();
        assertEquals(JobStatus.DONE, done.getStatus());
        assertEquals(JobStatus.FAILED, failed.getStatus());
        assertEquals("bad", failed.getError());
    }

    @Test
    void runningJobStoresWorkerProgress() {
        Job job = job(JobStatus.RUNNING);
        job.setWorkerJobId("0123456789abcdef0123456789abcdef");
        when(repository.findByStatusOrderByCreatedAtAsc(JobStatus.QUEUED)).thenReturn(List.of());
        when(repository.findByStatusOrderByCreatedAtAsc(JobStatus.RUNNING))
                .thenReturn(List.of(job));
        when(worker.status(job.getWorkerJobId()))
                .thenReturn(new WorkerStatus("RUNNING", null, 42, "transcribing"));
        new JobDispatcher(repository, worker).dispatch();
        assertEquals(42, job.getProgress());
        assertEquals("transcribing", job.getStage());
    }

    @Test
    void failedJobStoresWorkerProgressAndStage() {
        Job job = job(JobStatus.RUNNING);
        job.setWorkerJobId("0123456789abcdef0123456789abcdef");
        when(repository.findByStatusOrderByCreatedAtAsc(JobStatus.QUEUED)).thenReturn(List.of());
        when(repository.findByStatusOrderByCreatedAtAsc(JobStatus.RUNNING))
                .thenReturn(List.of(job));
        when(worker.status(job.getWorkerJobId()))
                .thenReturn(new WorkerStatus("FAILED", "bad", 37, "transcribing"));
        new JobDispatcher(repository, worker).dispatch();
        assertEquals(37, job.getProgress());
        assertEquals("transcribing", job.getStage());
    }

    @Test
    void storesWorkerFinishedAtAndDoesNotOverwriteIt() {
        Job job = job(JobStatus.RUNNING);
        job.setWorkerJobId("id");
        Instant first = Instant.parse("2026-12-26T16:30:24Z");
        job.setFinishedAt(first);
        when(repository.findByStatusOrderByCreatedAtAsc(JobStatus.QUEUED)).thenReturn(List.of());
        when(repository.findByStatusOrderByCreatedAtAsc(JobStatus.RUNNING))
                .thenReturn(List.of(job));
        when(worker.status("id"))
                .thenReturn(
                        new WorkerStatus("DONE", null, null, null, null, first.plusSeconds(20)));
        new JobDispatcher(repository, worker).dispatch();
        assertEquals(first, job.getFinishedAt());
    }

    @Test
    void fallsBackToNowWhenWorkerHasNoFinishedAt() {
        Job job = job(JobStatus.RUNNING);
        job.setWorkerJobId("id");
        when(repository.findByStatusOrderByCreatedAtAsc(JobStatus.QUEUED)).thenReturn(List.of());
        when(repository.findByStatusOrderByCreatedAtAsc(JobStatus.RUNNING))
                .thenReturn(List.of(job));
        when(worker.status("id")).thenReturn(new WorkerStatus("DONE", null));
        new JobDispatcher(repository, worker).dispatch();
        assertEquals(JobStatus.DONE, job.getStatus());
        org.junit.jupiter.api.Assertions.assertNotNull(job.getFinishedAt());
    }

    @Test
    void unavailableWorkerKeepsQueuedAndBadRequestFails() {
        Job retry = job(JobStatus.QUEUED);
        Job rejected = job(JobStatus.QUEUED);
        when(repository.findByStatusOrderByCreatedAtAsc(JobStatus.QUEUED))
                .thenReturn(List.of(retry, rejected));
        when(repository.findByStatusOrderByCreatedAtAsc(JobStatus.RUNNING)).thenReturn(List.of());
        when(worker.submit(retry)).thenThrow(new WorkerUnavailableException("offline", null));
        when(worker.submit(rejected)).thenThrow(new WorkerRejectedException("HTTP 400"));
        new JobDispatcher(repository, worker).dispatch();
        assertEquals(JobStatus.QUEUED, retry.getStatus());
        assertEquals(JobStatus.FAILED, rejected.getStatus());
    }

    @Test
    void ambiguousSubmissionFailsInsteadOfBeingResubmitted() {
        Job job = job(JobStatus.QUEUED);
        when(repository.findByStatusOrderByCreatedAtAsc(JobStatus.QUEUED))
                .thenReturn(List.of(job), List.of());
        when(repository.findByStatusOrderByCreatedAtAsc(JobStatus.RUNNING))
                .thenReturn(List.of(), List.of());
        when(worker.submit(job))
                .thenThrow(new WorkerSubmissionUnknownException("unreadable response"));

        JobDispatcher dispatcher = new JobDispatcher(repository, worker);
        dispatcher.dispatch();
        dispatcher.dispatch();

        assertEquals(JobStatus.FAILED, job.getStatus());
        verify(worker, times(1)).submit(job);
    }

    private Job job(JobStatus status) {
        Job job = new Job(UUID.randomUUID(), "https://youtu.be/x", "hi", null);
        job.setStatus(status);
        return job;
    }
}
