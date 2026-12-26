package com.saheblal.polydub.job;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class JobResponseTest {
    @Test
    void mapsCommonWorkerErrorsToFriendlyMessages() {
        assertEquals(
                "Video unavailable.",
                response(
                                "ERROR: [youtube] video unavailable: Video unavailable https://www.youtube.com/watch?v=x")
                        .error());
        assertEquals(
                "Download failed.",
                response("yt-dlp: ERROR: unable to download video data").error());
        assertEquals(
                "Dubbing failed. Check worker logs.",
                response("ERROR: Gemini API returned 503 Service Unavailable").error());
        assertEquals(
                "Dubbing failed. Check worker logs.",
                response("Hugging Face token is required").error());
        assertEquals("Missing Hugging Face token.", response("HF_TOKEN is required").error());
        assertEquals(
                "Missing translation API key.", response("GEMINI_API_KEY is required").error());
        assertEquals("API quota exceeded.", response("quota exceeded (429)").error());
        assertEquals("Speech synthesis failed.", response("edge-tts: synthesis failed").error());
        assertEquals(
                "Worker restarted while processing the job.",
                response("Job interrupted by worker restart").error());
        assertEquals(
                "Worker audio library is unavailable.",
                response("Could not load this library: torchaudio.so").error());
        assertEquals(
                "Worker model cache is not accessible.",
                response("Permission denied: /home/polydub/.cache/huggingface").error());
        assertEquals(
                "Worker job no longer exists.", response("Worker job no longer exists").error());
        assertEquals(
                "Failed while translating. Check worker logs.",
                response("Translation failed: Gemini returned 503", "translating").error());
        assertEquals(
                "Failed while mixing. Check worker logs.",
                response("ffmpeg exited with status 1", "mixing").error());
    }

    private JobResponse response(String error) {
        return response(error, "queued");
    }

    private JobResponse response(String error, String stage) {
        Job job = new Job(UUID.randomUUID(), "https://youtu.be/x", "en", null);
        job.setError(error);
        job.setStage(stage);
        return JobResponse.from(job);
    }
}
