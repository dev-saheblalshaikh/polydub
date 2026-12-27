package com.saheblal.polydub.job;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.saheblal.polydub.auth.User;
import com.saheblal.polydub.auth.UserRepository;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.task.scheduling.enabled=false")
@AutoConfigureMockMvc
@WithMockUser(username = "test@example.com")
class JobApiTest {

    @Autowired MockMvc mvc;
    @Autowired JobRepository repository;
    @Autowired UserRepository users;

    @BeforeEach
    void isolateDatabase() {
        repository.deleteAll();
        users.deleteAll();
        users.save(new User(UUID.randomUUID(), "Test", "test@example.com", "hash"));
    }

    @Test
    void createReturnsQueuedAndGetReturnsJob() throws Exception {
        String body =
                "{\"sourceUrl\":\"https://youtu.be/demo\",\"languages\":[\"hi\",\"mr\"],\"numSpeakers\":2}";
        String response =
                mvc.perform(
                                post("/api/jobs")
                                        .with(csrf())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(body))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("QUEUED"))
                        .andExpect(jsonPath("$.languages[0]").value("hi"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        String id = response.replaceAll(".*\\\"id\\\":\\\"([^\\\"]+)\\\".*", "$1");
        mvc.perform(get("/api/jobs/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));
    }

    @Test
    void rootServesWebPage() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(forwardedUrl("index.html"));
        mvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("PolyDub")));
    }

    @Test
    void pagedListWorks() throws Exception {
        mvc.perform(get("/api/jobs?page=0&size=10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    void anotherUsersJobReturns404() throws Exception {
        User other = users.save(new User(UUID.randomUUID(), "Other", "other@example.com", "hash"));
        Job job = new Job(UUID.randomUUID(), "https://youtu.be/other", "hi", null);
        job.setUser(other);
        repository.save(job);
        mvc.perform(get("/api/jobs/" + job.getId())).andExpect(status().isNotFound());
    }

    @Test
    void unknownIdReturns404() throws Exception {
        mvc.perform(get("/api/jobs/00000000-0000-0000-0000-000000000001"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void invalidUrlLanguageAndSpeakerCountAreRejected() throws Exception {
        mvc.perform(
                        post("/api/jobs")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"sourceUrl\":\"https://example.com/x\",\"languages\":[\"hi\"]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(
                        post("/api/jobs")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"sourceUrl\":\"https://youtu.be/x\",\"languages\":[\"fr\"]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(
                        post("/api/jobs")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"sourceUrl\":\"https://youtu.be/x\",\"languages\":[\"en\"],\"numSpeakers\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void timeRangeIsReturnedAndValidated() throws Exception {
        mvc.perform(
                        post("/api/jobs")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"sourceUrl\":\"https://youtu.be/x\",\"languages\":[\"en\"],\"startSeconds\":10,\"endSeconds\":30}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.startSeconds").value(10))
                .andExpect(jsonPath("$.endSeconds").value(30));
        mvc.perform(
                        post("/api/jobs")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"sourceUrl\":\"https://youtu.be/x\",\"languages\":[\"en\"],\"startSeconds\":30,\"endSeconds\":10}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void validationErrorNamesSourceUrlField() throws Exception {
        mvc.perform(
                        post("/api/jobs")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"sourceUrl\":\"https://example.com/x\",\"languages\":[\"hi\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(
                        jsonPath("$.message")
                                .value(org.hamcrest.Matchers.containsString("sourceUrl")));
    }

    @Test
    void validationErrorNamesLanguagesField() throws Exception {
        mvc.perform(
                        post("/api/jobs")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"sourceUrl\":\"https://youtu.be/x\",\"languages\":[\"fr\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(
                        jsonPath("$.message")
                                .value(org.hamcrest.Matchers.containsString("languages")));
    }

    @Test
    void validationErrorNamesNumSpeakersField() throws Exception {
        mvc.perform(
                        post("/api/jobs")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"sourceUrl\":\"https://youtu.be/x\",\"languages\":[\"en\"],\"numSpeakers\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(
                        jsonPath("$.message")
                                .value(org.hamcrest.Matchers.containsString("numSpeakers")));
    }

    @Test
    void malformedJsonReturnsBadRequest() throws Exception {
        mvc.perform(
                        post("/api/jobs")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{bad"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void badUuidReturnsBadRequest() throws Exception {
        mvc.perform(get("/api/jobs/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void listIsNewestFirstAndCapsPageSize() throws Exception {
        String body = "{\"sourceUrl\":\"https://youtu.be/x\",\"languages\":[\"en\"]}";
        String older =
                mvc.perform(
                                post("/api/jobs")
                                        .with(csrf())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(body))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        String newer =
                mvc.perform(
                                post("/api/jobs")
                                        .with(csrf())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(body))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        String olderId = older.replaceAll(".*\\\"id\\\":\\\"([^\\\"]+)\\\".*", "$1");
        String newerId = newer.replaceAll(".*\\\"id\\\":\\\"([^\\\"]+)\\\".*", "$1");
        mvc.perform(get("/api/jobs?page=0&size=1000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.content[0].id").value(newerId))
                .andExpect(jsonPath("$.content[1].id").value(olderId));
    }
}
