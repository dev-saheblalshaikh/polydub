package com.saheblal.polydub.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import com.saheblal.polydub.job.Job;
import com.saheblal.polydub.job.JobRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceTest {
    @Test
    void claimingExistingJobsDoesNotChangeFinishedAt() {
        UserRepository users = mock(UserRepository.class);
        JobRepository jobs = mock(JobRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        User user = new User(UUID.randomUUID(), "A", "a@example.com", "hash");
        Job job = new Job(UUID.randomUUID(), "https://youtu.be/x", "en", null);
        Instant finished = Instant.parse("2026-12-26T16:30:24Z");
        job.setFinishedAt(finished);
        when(users.findByEmailIgnoreCase("a@example.com")).thenReturn(java.util.Optional.empty());
        when(users.save(any())).thenReturn(user);
        when(users.count()).thenReturn(1L);
        when(encoder.encode("password1")).thenReturn("encoded");
        when(jobs.findByUserIsNull()).thenReturn(List.of(job));
        new AuthService(users, jobs, encoder).signup("A", "a@example.com", "password1");
        assertEquals(finished, job.getFinishedAt());
    }
}
