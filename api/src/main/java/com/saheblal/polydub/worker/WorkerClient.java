package com.saheblal.polydub.worker;

import com.saheblal.polydub.job.Job;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.UnknownHostException;
import java.util.List;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

public class WorkerClient {
    private final RestClient client;
    private final RestClient outputClient;

    public WorkerClient(RestClient client) {
        this(client, client);
    }

    public WorkerClient(RestClient client, RestClient outputClient) {
        this.client = client;
        this.outputClient = outputClient;
    }

    public WorkerDownload openOutput(String workerJobId, String language) {
        try {
            return outputClient
                    .get()
                    .uri("/jobs/{id}/output/{lang}", workerJobId, language)
                    .exchange(
                            (request, response) -> {
                                if (response.getStatusCode().value() == 404) {
                                    response.close();
                                    throw new WorkerOutputNotFoundException();
                                }
                                if (!response.getStatusCode().is2xxSuccessful()) {
                                    int status = response.getStatusCode().value();
                                    response.close();
                                    throw new WorkerUnavailableException(
                                            "Worker returned " + status, null);
                                }
                                return new WorkerDownload(response);
                            },
                            false);
        } catch (WorkerOutputNotFoundException | WorkerUnavailableException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new WorkerUnavailableException("Worker unavailable", ex);
        }
    }

    public String submit(Job job) {
        try {
            WorkerJobResponse response =
                    client.post()
                            .uri("/jobs")
                            .body(
                                    new WorkerJobRequest(
                                            job.getSourceUrl(),
                                            List.of(job.getLanguages().split(",")),
                                            job.getNumSpeakers(),
                                            java.util.Map.of(),
                                            job.getStartSeconds(),
                                            job.getEndSeconds()))
                            .retrieve()
                            .onStatus(
                                    HttpStatusCode::isError,
                                    (request, response1) -> {
                                        throw new WorkerHttpException(
                                                response1.getStatusCode().value());
                                    })
                            .body(WorkerJobResponse.class);
            if (response == null || response.id() == null || response.id().isBlank())
                throw new WorkerSubmissionUnknownException(
                        "Worker accepted the request but returned no job id");
            return response.id();
        } catch (WorkerHttpException ex) {
            if (ex.status >= 500)
                throw new WorkerUnavailableException("Worker returned " + ex.status, ex);
            throw new WorkerRejectedException("Worker rejected job: HTTP " + ex.status);
        } catch (WorkerRejectedException | WorkerSubmissionUnknownException ex) {
            throw ex;
        } catch (ResourceAccessException ex) {
            if (isConnectionRefused(ex))
                throw new WorkerUnavailableException("Worker connection failed", ex);
            throw new WorkerSubmissionUnknownException(
                    "Worker POST outcome is unknown: " + causeMessage(ex), ex);
        } catch (RestClientException ex) {
            throw new WorkerSubmissionUnknownException(
                    "Worker response was unreadable: " + causeMessage(ex), ex);
        } catch (Exception ex) {
            throw new WorkerUnavailableException("Worker unavailable", ex);
        }
    }

    public WorkerStatus status(String workerJobId) {
        try {
            WorkerStatus response =
                    client.get()
                            .uri("/jobs/{id}", workerJobId)
                            .retrieve()
                            .onStatus(
                                    HttpStatusCode::isError,
                                    (request, response1) -> {
                                        throw new WorkerHttpException(
                                                response1.getStatusCode().value());
                                    })
                            .body(WorkerStatus.class);
            return response == null
                    ? new WorkerStatus("FAILED", "Worker returned no status")
                    : response;
        } catch (WorkerHttpException ex) {
            if (ex.status >= 500)
                throw new WorkerUnavailableException("Worker returned " + ex.status, ex);
            if (ex.status == 404) throw new WorkerRejectedException("Worker job no longer exists");
            throw new WorkerRejectedException("Worker status request rejected: HTTP " + ex.status);
        } catch (Exception ex) {
            throw new WorkerUnavailableException("Worker unavailable", ex);
        }
    }

    public List<String> availableOutputs(String workerJobId) {
        try {
            WorkerStatus response =
                    client.get()
                            .uri("/jobs/{id}", workerJobId)
                            .retrieve()
                            .onStatus(
                                    HttpStatusCode::isError,
                                    (request, response1) -> {
                                        throw new WorkerHttpException(
                                                response1.getStatusCode().value());
                                    })
                            .body(WorkerStatus.class);
            return response == null || response.outputs() == null ? List.of() : response.outputs();
        } catch (WorkerHttpException ex) {
            if (ex.status == 404) throw new WorkerRejectedException("Worker job no longer exists");
            throw new WorkerUnavailableException("Worker returned " + ex.status, ex);
        } catch (RestClientException ex) {
            throw new WorkerUnavailableException("Worker unavailable", ex);
        }
    }

    private record WorkerJobRequest(
            String url,
            List<String> languages,
            Integer num_speakers,
            java.util.Map<String, String> genders,
            Integer start_seconds,
            Integer end_seconds) {}

    private record WorkerJobResponse(String id) {}

    private static class WorkerHttpException extends RuntimeException {
        final int status;

        WorkerHttpException(int status) {
            this.status = status;
        }
    }

    private static boolean isConnectionRefused(Throwable error) {
        for (Throwable current = error; current != null; current = current.getCause())
            if (current instanceof ConnectException
                    || current instanceof NoRouteToHostException
                    || current instanceof UnknownHostException) return true;
        return false;
    }

    private static String causeMessage(Throwable error) {
        return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
    }
}
