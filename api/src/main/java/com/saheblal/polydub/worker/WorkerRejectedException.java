package com.saheblal.polydub.worker;

public class WorkerRejectedException extends RuntimeException {

    public WorkerRejectedException(String message) {
        super(message);
    }
}
