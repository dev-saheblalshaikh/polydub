package com.saheblal.polydub.worker;

import com.saheblal.polydub.job.Job;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class WorkerClientTest {
    @Test
    void opensOneStreamingResponseAndPreservesBytes() throws Exception {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://worker.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        WorkerClient client = new WorkerClient(builder.build());
        byte[] bytes = "video".getBytes();
        server.expect(requestTo("http://worker.test/jobs/id/output/hi"))
                .andRespond(withSuccess(bytes, MediaType.parseMediaType("video/mp4")));
        try (WorkerDownload download = client.openOutput("id", "hi")) {
            assertArrayEquals(bytes, download.body().readAllBytes());
        }
        server.verify();
    }
    @Test
    void usesOpaqueWorkerIdWithoutDashesForStatusUrl() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://worker.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        WorkerClient client = new WorkerClient(builder.build());
        String id = "0123456789abcdef0123456789abcdef";
        server.expect(requestTo("http://worker.test/jobs/" + id))
                .andRespond(withSuccess("{\"status\":\"DONE\"}", MediaType.APPLICATION_JSON));

        assertEquals("DONE", client.status(id).status());
        server.verify();
    }

    @Test
    void realResponseIdCanBeSubmittedAndRead() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://worker.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        WorkerClient client = new WorkerClient(builder.build());
        Job job = new Job(UUID.randomUUID(), "https://youtu.be/example", "hi", null);
        String id = "0123456789abcdef0123456789abcdef";
        server.expect(requestTo("http://worker.test/jobs"))
                .andRespond(withSuccess("{\"id\":\"" + id + "\"}", MediaType.APPLICATION_JSON));

        assertEquals(id, client.submit(job));
        server.verify();
    }
}
