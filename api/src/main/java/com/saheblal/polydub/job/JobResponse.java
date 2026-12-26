package com.saheblal.polydub.job;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public record JobResponse(
        UUID id,
        String sourceUrl,
        List<String> languages,
        Integer numSpeakers,
        JobStatus status,
        String error,
        Integer progress,
        String stage,
        String workerJobId,
        Instant createdAt,
        Instant updatedAt) {

    static JobResponse from(Job job) {
        return new JobResponse(
                job.getId(),
                job.getSourceUrl(),
                Arrays.asList(job.getLanguages().split(",")),
                job.getNumSpeakers(),
                job.getStatus(),
                job.getError(),
                job.getProgress(),
                job.getStage(),
                job.getWorkerJobId(),
                job.getCreatedAt(),
                job.getUpdatedAt());
    }
}
