package com.saheblal.polydub.worker;

public class WorkerUnavailableException extends RuntimeException {

    public WorkerUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
