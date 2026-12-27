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
        Integer startSeconds,
        Integer endSeconds,
        JobStatus status,
        String error,
        Integer progress,
        String stage,
        String workerJobId,
        Instant createdAt,
        Instant updatedAt,
        Instant finishedAt) {

    static JobResponse from(Job job) {
        return new JobResponse(
                job.getId(),
                job.getSourceUrl(),
                Arrays.asList(job.getLanguages().split(",")),
                job.getNumSpeakers(),
                job.getStartSeconds(),
                job.getEndSeconds(),
                job.getStatus(),
                friendlyError(job.getError(), job.getStage()),
                job.getProgress(),
                job.getStage(),
                job.getWorkerJobId(),
                job.getCreatedAt(),
                job.getUpdatedAt(),
                job.getFinishedAt());
    }

    private static String friendlyError(String error, String stage) {
        if (error == null) return null;
        String value = error.toLowerCase();
        if (value.contains("[youtube]") && value.contains("video unavailable"))
            return "Video unavailable.";
        if (value.contains("yt-dlp") && (value.contains("download") || value.contains("error:")))
            return "Download failed.";
        if (value.contains("hf_token")) return "Missing Hugging Face token.";
        if (value.contains("gemini_api_key") || value.contains("api key"))
            return "Missing translation API key.";
        if (value.contains("quota") || value.contains("429")) return "API quota exceeded.";
        if (value.contains("tts failed") || value.contains("edge-tts"))
            return "Speech synthesis failed.";
        if (value.contains("worker restart") || value.contains("interrupted"))
            return "Worker restarted while processing the job.";
        if (value.contains("torchaudio.so") || value.contains("could not load this library"))
            return "Worker audio library is unavailable.";
        if (value.contains("permission denied") && value.contains("huggingface"))
            return "Worker model cache is not accessible.";
        if (value.contains("worker job no longer exists")) return "Worker job no longer exists.";
        if (value.contains("start time is beyond the video length"))
            return "Start time is beyond the video length.";
        String name = stage == null ? "processing" : stage;
        return switch (name) {
            case "transcribing" -> "Failed while transcribing. Check worker logs.";
            case "translating" -> "Failed while translating. Check worker logs.";
            case "voicing" -> "Failed while voicing. Check worker logs.";
            case "mixing" -> "Failed while mixing. Check worker logs.";
            default -> "Dubbing failed. Check worker logs.";
        };
    }
}
