package com.saheblal.polydub.worker;

public class WorkerSubmissionUnknownException extends RuntimeException {

    public WorkerSubmissionUnknownException(String message) {
        super(message);
    }

    public WorkerSubmissionUnknownException(String message, Throwable cause) {
        super(message, cause);
    }
}
