package com.saheblal.polydub.auth;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.saheblal.polydub.job.JobRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.annotation.DirtiesContext.MethodMode;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.task.scheduling.enabled=false")
@AutoConfigureMockMvc
class AuthApiTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired JobRepository jobs;

    @BeforeEach
    void clean() {
        jobs.deleteAll();
        users.deleteAll();
    }

    @Test
    void signupLoginLogoutAndMe() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(
                        post("/api/auth/signup")
                                .session(session)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"A\",\"email\":\"A@EXAMPLE.COM\",\"password\":\"password1\"}"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk());
        mvc.perform(post("/api/auth/logout").session(session).with(csrf()))
                .andExpect(status().isNoContent());
        assertTrue(session.isInvalid());
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    // csrf() in other tests swaps out the cookie repository, so start clean
    @Test
    @DirtiesContext(methodMode = MethodMode.BEFORE_METHOD)
    void browserCookieTokenWorksAcrossSignupLoginLogout() throws Exception {
        var tokenResponse = mvc.perform(get("/login.html")).andReturn().getResponse();
        Cookie cookie = tokenResponse.getCookie("XSRF-TOKEN");
        String token = cookie.getValue();
        String signup =
                "{\"name\":\"A\",\"email\":\"browser@example.com\",\"password\":\"password1\"}";
        var signedUp =
                mvc.perform(
                                post("/api/auth/signup")
                                        .cookie(cookie)
                                        .header("X-XSRF-TOKEN", token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(signup))
                        .andExpect(status().isCreated())
                        .andReturn();
        Cookie fresh = signedUp.getResponse().getCookie("XSRF-TOKEN");
        mvc.perform(post("/api/auth/logout").cookie(fresh).header("X-XSRF-TOKEN", fresh.getValue()))
                .andExpect(status().isNoContent());
        Cookie afterLogout =
                mvc.perform(get("/login.html")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        mvc.perform(
                        post("/api/auth/login")
                                .cookie(afterLogout)
                                .header("X-XSRF-TOKEN", afterLogout.getValue())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\"browser@example.com\",\"password\":\"password1\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void duplicateEmailIsRejectedCaseInsensitively() throws Exception {
        String body = "{\"name\":\"A\",\"email\":\"a@example.com\",\"password\":\"password1\"}";
        mvc.perform(
                        post("/api/auth/signup")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isCreated());
        mvc.perform(
                        post("/api/auth/signup")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body.replace("a@example.com", "A@EXAMPLE.COM")))
                .andExpect(status().isConflict());
    }

    // csrf() in other tests swaps out the cookie repository, so start clean
    @Test
    @DirtiesContext(methodMode = MethodMode.BEFORE_METHOD)
    void unauthenticatedJobsAndCsrfAreRejected() throws Exception {
        mvc.perform(get("/api/jobs")).andExpect(status().isUnauthorized());
        Cookie cookie =
                mvc.perform(get("/login.html")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        mvc.perform(get("/api/jobs").header("X-XSRF-TOKEN", cookie.getValue()).cookie(cookie))
                .andExpect(status().isUnauthorized());
        mvc.perform(
                        post("/api/auth/signup")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"A\",\"email\":\"a@example.com\",\"password\":\"password1\"}"))
                .andExpect(status().isForbidden());
    }
}
