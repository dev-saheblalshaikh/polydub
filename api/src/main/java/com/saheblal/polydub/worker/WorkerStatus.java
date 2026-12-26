package com.saheblal.polydub.worker;

public record WorkerStatus(
        String status,
        String error,
        Integer progress,
        String stage,
        java.util.List<String> outputs) {
    public WorkerStatus(String status, String error, Integer progress, String stage) {
        this(status, error, progress, stage, null);
    }

    public WorkerStatus(String status, String error) {
        this(status, error, null, null, null);
    }
}
