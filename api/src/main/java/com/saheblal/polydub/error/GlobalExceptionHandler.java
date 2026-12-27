package com.saheblal.polydub.error;

import com.saheblal.polydub.auth.SignupException;
import com.saheblal.polydub.job.JobNotFoundException;
import com.saheblal.polydub.job.JobOutputNotFoundException;
import com.saheblal.polydub.job.JobOutputNotReadyException;
import com.saheblal.polydub.worker.WorkerOutputNotFoundException;
import com.saheblal.polydub.worker.WorkerUnavailableException;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(SignupException.class)
    ResponseEntity<ErrorResponse> signup(SignupException ex) {
        return ResponseEntity.status(ex.getStatus()).body(error("SIGNUP_FAILED", ex.getMessage()));
    }

    @ExceptionHandler(AuthenticationException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    ErrorResponse unauthorized(AuthenticationException ex) {
        return error("UNAUTHORIZED", "Wrong email or password");
    }

    @ExceptionHandler(JobNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    ErrorResponse notFound(JobNotFoundException ex) {
        return error("NOT_FOUND", ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ErrorResponse invalid(MethodArgumentNotValidException ex) {
        String fields =
                ex.getBindingResult().getFieldErrors().stream()
                        .map(e -> e.getField() + ": " + e.getDefaultMessage())
                        .distinct()
                        .reduce((a, b) -> a + "; " + b)
                        .orElse("Invalid request");
        return error("VALIDATION_ERROR", fields);
    }

    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class
    })
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ErrorResponse malformed(Exception ex) {
        return error("BAD_REQUEST", "Malformed request");
    }

    @ExceptionHandler({JobOutputNotFoundException.class, WorkerOutputNotFoundException.class})
    @ResponseStatus(HttpStatus.NOT_FOUND)
    ErrorResponse outputNotFound(Exception ex) {
        return error("NOT_FOUND", "Output not found");
    }

    @ExceptionHandler(JobOutputNotReadyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    ErrorResponse outputNotReady(JobOutputNotReadyException ex) {
        return error("NOT_READY", "Job is not DONE");
    }

    @ExceptionHandler(WorkerUnavailableException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    ErrorResponse workerUnavailable(WorkerUnavailableException ex) {
        return error("WORKER_UNAVAILABLE", "Worker unavailable");
    }

    private ErrorResponse error(String code, String message) {
        return new ErrorResponse(code, message, Instant.now());
    }
}
