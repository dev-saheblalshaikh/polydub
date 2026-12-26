package com.saheblal.polydub.job;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public record JobResponse(
        UUID id,
        String sourceUrl,
        List<String> languages,
        Integer numSpeakers,
        JobStatus status,
        String error,
        Integer progress,
        String stage,
        String workerJobId,
        Instant createdAt,
        Instant updatedAt) {

    static JobResponse from(Job job) {
        return new JobResponse(
                job.getId(),
                job.getSourceUrl(),
                Arrays.asList(job.getLanguages().split(",")),
                job.getNumSpeakers(),
                job.getStatus(),
                friendlyError(job.getError()),
                job.getProgress(),
                job.getStage(),
                job.getWorkerJobId(),
                job.getCreatedAt(),
                job.getUpdatedAt());
    }

    private static String friendlyError(String error) {
        if (error == null) return null;
        String value = error.toLowerCase();
        if (value.contains("unavailable") || value.contains("video unavailable"))
            return "Video unavailable.";
        if (value.contains("download") || value.contains("yt-dlp")) return "Download failed.";
        if (value.contains("hf_token") || value.contains("hugging face"))
            return "Missing Hugging Face token.";
        if (value.contains("gemini_api_key") || value.contains("api key"))
            return "Missing translation API key.";
        if (value.contains("quota") || value.contains("429")) return "API quota exceeded.";
        if (value.contains("tts") || value.contains("speech") || value.contains("edge-tts"))
            return "Speech synthesis failed.";
        if (value.contains("worker restart") || value.contains("interrupted"))
            return "Worker restarted while processing the job.";
        return "Dubbing failed. Check worker logs.";
    }
}
