package com.saheblal.polydub.auth;

import org.springframework.http.HttpStatus;

public class SignupException extends RuntimeException {

    private final HttpStatus status;

    public SignupException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
