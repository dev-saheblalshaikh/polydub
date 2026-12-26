package com.saheblal.polydub.job;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.saheblal.polydub.error.GlobalExceptionHandler;
import com.saheblal.polydub.worker.WorkerDownload;
import com.saheblal.polydub.worker.WorkerOutputNotFoundException;
import com.saheblal.polydub.worker.WorkerUnavailableException;
import java.io.ByteArrayInputStream;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class JobOutputControllerTest {
    private JobService service;
    private MockMvc mvc;
    private final UUID id = UUID.randomUUID();
    private Job job;

    @BeforeEach
    void setUp() {
        service = mock(JobService.class);
        mvc =
                MockMvcBuilders.standaloneSetup(new JobController(service))
                        .setControllerAdvice(new GlobalExceptionHandler())
                        .build();
        job = new Job(id, "https://youtu.be/x", "hi", null);
        job.setStatus(JobStatus.DONE);
        job.setWorkerJobId("worker-id");
        when(service.find(id)).thenReturn(job);
    }

    @Test
    void successfulDownloadUsesAsyncBytesAndHeaders() throws Exception {
        WorkerDownload download = mock(WorkerDownload.class);
        when(download.body()).thenReturn(new ByteArrayInputStream(new byte[] {1, 2, 3}));
        HttpHeaders headers = new HttpHeaders();
        headers.setContentLength(3);
        when(download.headers()).thenReturn(headers);
        when(service.openOutput(job, "hi")).thenReturn(download);
        var initial =
                mvc.perform(MockMvcRequestBuilders.get("/api/jobs/{id}/output/hi", id))
                        .andExpect(request().asyncStarted())
                        .andReturn();
        mvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .asyncDispatch(initial))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.valueOf("video/mp4")))
                .andExpect(header().string("Content-Length", "3"))
                .andExpect(content().bytes(new byte[] {1, 2, 3}));
    }

    @Test
    void worker404Returns404() throws Exception {
        when(service.openOutput(job, "hi")).thenThrow(new WorkerOutputNotFoundException());
        mvc.perform(MockMvcRequestBuilders.get("/api/jobs/{id}/output/hi", id))
                .andExpect(status().isNotFound());
    }

    @Test
    void languageNotRequestedReturns404() throws Exception {
        mvc.perform(MockMvcRequestBuilders.get("/api/jobs/{id}/output/mr", id))
                .andExpect(status().isNotFound());
    }

    @Test
    void notDoneReturns409() throws Exception {
        job.setStatus(JobStatus.RUNNING);
        mvc.perform(MockMvcRequestBuilders.get("/api/jobs/{id}/output/hi", id))
                .andExpect(status().isConflict());
    }

    @Test
    void workerUnavailableReturns503() throws Exception {
        when(service.openOutput(job, "hi"))
                .thenThrow(new WorkerUnavailableException("offline", null));
        mvc.perform(MockMvcRequestBuilders.get("/api/jobs/{id}/output/hi", id))
                .andExpect(status().isServiceUnavailable());
    }
}
