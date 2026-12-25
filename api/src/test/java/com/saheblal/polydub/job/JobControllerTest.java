package com.saheblal.polydub.job;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(JobController.class)
@Import({JobService.class, com.saheblal.polydub.error.GlobalExceptionHandler.class})
class JobControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean JobRepository repository;
    @Test void validationRejectsNonYoutube() throws Exception {
        mvc.perform(post("/api/jobs").contentType("application/json").content("{\"sourceUrl\":\"https://example.com/x\",\"languages\":[\"hi\"]}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
}
