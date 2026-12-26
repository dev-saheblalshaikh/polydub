package com.saheblal.polydub.job;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class JobResponseTest {
    @Test
    void mapsCommonWorkerErrorsToFriendlyMessages() {
        assertEquals("Video unavailable.", response("video unavailable").error());
        assertEquals("Download failed.", response("yt-dlp download failed").error());
        assertEquals("Missing Hugging Face token.", response("HF_TOKEN is required").error());
        assertEquals(
                "Missing translation API key.", response("GEMINI_API_KEY is required").error());
        assertEquals("API quota exceeded.", response("quota exceeded (429)").error());
        assertEquals("Speech synthesis failed.", response("edge-tts failed").error());
        assertEquals(
                "Worker restarted while processing the job.",
                response("Job interrupted by worker restart").error());
        assertEquals(
                "Dubbing failed. Check worker logs.", response("unexpected traceback").error());
    }

    private JobResponse response(String error) {
        Job job = new Job(UUID.randomUUID(), "https://youtu.be/x", "en", null);
        job.setError(error);
        return JobResponse.from(job);
    }
}
