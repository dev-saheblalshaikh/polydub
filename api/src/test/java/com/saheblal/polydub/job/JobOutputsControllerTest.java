package com.saheblal.polydub.job;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.saheblal.polydub.error.GlobalExceptionHandler;
import com.saheblal.polydub.worker.WorkerUnavailableException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class JobOutputsControllerTest {
    @Mock JobService service;
    MockMvc mvc;
    UUID id;
    Job job;

    @BeforeEach
    void setUp() {
        id = UUID.randomUUID();
        job = new Job(id, "https://youtu.be/x", "en,hi", null);
        mvc =
                MockMvcBuilders.standaloneSetup(new JobController(service))
                        .setControllerAdvice(new GlobalExceptionHandler())
                        .build();
        when(service.find(id)).thenReturn(job);
    }

    @Test
    void returnsAvailableFiles() throws Exception {
        job.setStatus(JobStatus.DONE);
        job.setWorkerJobId("worker-id");
        when(service.availableOutputs(job)).thenReturn(List.of("en"));
        mvc.perform(get("/api/jobs/{id}/outputs", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available[0]").value("en"));
    }

    @Test
    void rejectsJobThatIsNotDone() throws Exception {
        when(service.availableOutputs(job)).thenThrow(new JobOutputNotReadyException());
        mvc.perform(get("/api/jobs/{id}/outputs", id)).andExpect(status().isConflict());
    }

    @Test
    void returnsEmptyWhenWorkerJobIsMissing() throws Exception {
        job.setStatus(JobStatus.DONE);
        mvc.perform(get("/api/jobs/{id}/outputs", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").isEmpty());
    }

    @Test
    void mapsWorkerUnreachableTo503() throws Exception {
        job.setStatus(JobStatus.DONE);
        job.setWorkerJobId("worker-id");
        when(service.availableOutputs(job))
                .thenThrow(new WorkerUnavailableException("offline", null));
        mvc.perform(get("/api/jobs/{id}/outputs", id)).andExpect(status().isServiceUnavailable());
    }
}
