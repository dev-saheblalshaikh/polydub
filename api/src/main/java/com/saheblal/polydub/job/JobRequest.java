package com.saheblal.polydub.job;

import jakarta.validation.constraints.*;
import java.util.List;

public record JobRequest(
        @NotBlank @Pattern(regexp = "https://(www\\.)?youtube\\.com/.+|https://m\\.youtube\\.com/.+|https://youtu\\.be/.+") String sourceUrl,
        @NotEmpty List<@Pattern(regexp = "en|hi|mr") String> languages,
        @Positive Integer numSpeakers) {}
