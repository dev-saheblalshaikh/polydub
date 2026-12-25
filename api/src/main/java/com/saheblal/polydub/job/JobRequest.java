package com.saheblal.polydub.job;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

public record JobRequest(
        @NotBlank
        @Pattern(regexp = "https://(www\\.)?youtube\\.com/.+|https://m\\.youtube\\.com/.+|https://youtu\\.be/.+")
        String sourceUrl,
        @NotEmpty
        List<@Pattern(regexp = "en|hi|mr") String> languages,
        @Positive
        Integer numSpeakers) {

}
