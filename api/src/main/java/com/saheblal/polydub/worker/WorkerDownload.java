package com.saheblal.polydub.worker;

import java.io.IOException;
import java.io.InputStream;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.ClientHttpResponse;

public final class WorkerDownload implements AutoCloseable {
    private final ClientHttpResponse response;

    public WorkerDownload(ClientHttpResponse response) {
        this.response = response;
    }

    public InputStream body() throws IOException {
        return response.getBody();
    }

    public HttpHeaders headers() {
        return response.getHeaders();
    }

    @Override
    public void close() throws IOException {
        response.close();
    }
}
