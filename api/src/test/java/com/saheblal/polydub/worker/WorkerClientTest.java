package com.saheblal.polydub.worker;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.saheblal.polydub.job.Job;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class WorkerClientTest {
    @Test
    void localServer404ClosesAndMapsToMissing() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext(
                "/jobs/id/output/hi",
                exchange -> {
                    exchange.sendResponseHeaders(404, -1);
                    exchange.close();
                });
        server.start();
        try {
            JdkClientHttpRequestFactory factory =
                    new JdkClientHttpRequestFactory(
                            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build());
            factory.setReadTimeout(Duration.ofSeconds(1));
            WorkerClient client =
                    new WorkerClient(
                            RestClient.builder()
                                    .baseUrl("http://127.0.0.1:" + server.getAddress().getPort())
                                    .requestFactory(factory)
                                    .build());
            org.junit.jupiter.api.Assertions.assertThrows(
                    WorkerOutputNotFoundException.class, () -> client.openOutput("id", "hi"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void localServer500ClosesAndMapsToUnavailable() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext(
                "/jobs/id/output/hi",
                exchange -> {
                    exchange.sendResponseHeaders(500, -1);
                    exchange.close();
                });
        server.start();
        try {
            WorkerClient client =
                    new WorkerClient(
                            RestClient.builder()
                                    .baseUrl("http://127.0.0.1:" + server.getAddress().getPort())
                                    .build());
            org.junit.jupiter.api.Assertions.assertThrows(
                    WorkerUnavailableException.class, () -> client.openOutput("id", "hi"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void localServerConnectionRefusedMapsToUnavailable() throws Exception {
        ServerSocket socket = new ServerSocket(0);
        int port = socket.getLocalPort();
        socket.close();
        WorkerClient client =
                new WorkerClient(RestClient.builder().baseUrl("http://127.0.0.1:" + port).build());
        org.junit.jupiter.api.Assertions.assertThrows(
                WorkerUnavailableException.class, () -> client.openOutput("id", "hi"));
    }

    @Test
    void localServerTruncatedBodyThrowsIOException() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext(
                "/jobs/id/output/hi",
                exchange -> {
                    exchange.getResponseHeaders().set("Content-Length", "10");
                    exchange.getResponseHeaders().set("Connection", "close");
                    exchange.sendResponseHeaders(200, 10);
                    exchange.getResponseBody().write(new byte[] {1, 2});
                    exchange.getResponseBody().flush();
                    exchange.getResponseBody().close();
                });
        server.start();
        try {
            JdkClientHttpRequestFactory factory =
                    new JdkClientHttpRequestFactory(
                            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build());
            factory.setReadTimeout(Duration.ofSeconds(1));
            WorkerClient client =
                    new WorkerClient(
                            RestClient.builder()
                                    .baseUrl("http://127.0.0.1:" + server.getAddress().getPort())
                                    .requestFactory(factory)
                                    .build());
            try (WorkerDownload download = client.openOutput("id", "hi")) {
                org.junit.jupiter.api.Assertions.assertThrows(
                        IOException.class, () -> download.body().readAllBytes());
            }
        } finally {
            server.stop(0);
        }
    }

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
