package com.saheblal.polydub.worker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import com.saheblal.polydub.job.Job;
import com.saheblal.polydub.job.JobRepository;
import com.saheblal.polydub.job.JobStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FinishedAtBackfillTest {
    @Test
    void fillsNullFinishedAtAndIsIdempotent() throws Exception {
        JobRepository repository = mock(JobRepository.class);
        WorkerClient worker = mock(WorkerClient.class);
        Job job = new Job(UUID.randomUUID(), "https://youtu.be/x", "en", null);
        job.setStatus(JobStatus.DONE);
        job.setWorkerJobId("worker");
        Instant finished = Instant.parse("2026-12-26T16:30:24Z");
        when(repository.findByStatusInAndFinishedAtIsNullAndWorkerJobIdIsNotNull(anyList()))
                .thenReturn(List.of(job), List.of());
        when(worker.status("worker"))
                .thenReturn(new WorkerStatus("DONE", null, null, null, null, finished));
        FinishedAtBackfill backfill = new FinishedAtBackfill(repository, worker);
        backfill.run(null);
        backfill.run(null);
        assertEquals(finished, job.getFinishedAt());
        verify(worker, times(1)).status("worker");
    }
}
