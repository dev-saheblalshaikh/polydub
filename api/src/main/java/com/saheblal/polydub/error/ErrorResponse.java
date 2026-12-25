package com.saheblal.polydub.error;

import java.time.Instant;

public record ErrorResponse(String code, String message, Instant timestamp) {
}
