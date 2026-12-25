package com.saheblal.polydub.error;

import com.saheblal.polydub.job.JobNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(JobNotFoundException.class) @ResponseStatus(HttpStatus.NOT_FOUND)
    ErrorResponse notFound(JobNotFoundException ex) { return error("NOT_FOUND", ex.getMessage()); }
    @ExceptionHandler(MethodArgumentNotValidException.class) @ResponseStatus(HttpStatus.BAD_REQUEST)
    ErrorResponse invalid(MethodArgumentNotValidException ex) { return error("VALIDATION_ERROR", "Invalid request"); }
    private ErrorResponse error(String code, String message) { return new ErrorResponse(code, message, Instant.now()); }
}
