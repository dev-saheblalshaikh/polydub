package com.saheblal.polydub.worker;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.client.RestClient;

@Configuration
@EnableScheduling
public class WorkerConfiguration {

    @Bean
    WorkerClient workerClient(
            @Value("${polydub.worker.url}") String url,
            @Value("${polydub.worker.connect-timeout}") Duration connect,
            @Value("${polydub.worker.read-timeout}") Duration read) {
        JdkClientHttpRequestFactory factory =
                new JdkClientHttpRequestFactory(
                        HttpClient.newBuilder()
                                .version(HttpClient.Version.HTTP_1_1)
                                .connectTimeout(connect)
                                .build());
        factory.setReadTimeout(read);
        JdkClientHttpRequestFactory outputFactory =
                new JdkClientHttpRequestFactory(
                        HttpClient.newBuilder()
                                .version(HttpClient.Version.HTTP_1_1)
                                .connectTimeout(connect)
                                .build());
        outputFactory.setReadTimeout(Duration.ofHours(1));
        return new WorkerClient(
                RestClient.builder().baseUrl(url).requestFactory(factory).build(),
                RestClient.builder().baseUrl(url).requestFactory(outputFactory).build());
    }
}
