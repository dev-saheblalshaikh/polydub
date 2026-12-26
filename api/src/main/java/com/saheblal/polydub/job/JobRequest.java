package com.saheblal.polydub.job;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.util.List;

public record JobRequest(
        @NotBlank
                @Pattern(
                        regexp =
                                "https://(www\\.)?youtube\\.com/.+|https://m\\.youtube\\.com/.+|https://youtu\\.be/.+")
                String sourceUrl,
        @NotEmpty List<@Pattern(regexp = "en|hi|mr") String> languages,
        @Positive Integer numSpeakers,
        @jakarta.validation.constraints.PositiveOrZero Integer startSeconds,
        @Positive Integer endSeconds) {
    @AssertTrue(message = "endSeconds must be greater than startSeconds")
    public boolean isValidRange() {
        return endSeconds == null || endSeconds > (startSeconds == null ? 0 : startSeconds);
    }
}
