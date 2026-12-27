package com.saheblal.polydub.worker;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;

public record WorkerStatus(
        String status,
        String error,
        Integer progress,
        String stage,
        java.util.List<String> outputs,
        @JsonProperty("finished_at") Instant finishedAt) {

    public WorkerStatus(String status, String error, Integer progress, String stage) {
        this(status, error, progress, stage, null, null);
    }

    public WorkerStatus(String status, String error) {
        this(status, error, null, null, null, null);
    }
}
