package com.saheblal.polydub.worker;

public record WorkerStatus(String status, String error, Integer progress, String stage) {
    public WorkerStatus(String status, String error) {
        this(status, error, null, null);
    }
}
