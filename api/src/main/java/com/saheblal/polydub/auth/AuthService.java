package com.saheblal.polydub.auth;

import com.saheblal.polydub.job.JobRepository;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService implements UserDetailsService {

    private final UserRepository users;
    private final JobRepository jobs;
    private final PasswordEncoder encoder;

    public AuthService(UserRepository users, JobRepository jobs, PasswordEncoder encoder) {
        this.users = users;
        this.jobs = jobs;
        this.encoder = encoder;
    }

    @Transactional
    public User signup(String name, String email, String password) {
        int bytes = password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        if (bytes < 8 || bytes > 72) {
            throw new SignupException(HttpStatus.BAD_REQUEST, "Password must be 8 to 72 bytes");
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (users.findByEmailIgnoreCase(normalized).isPresent()) {
            throw new SignupException(HttpStatus.CONFLICT, "Email already exists");
        }
        User user;
        try {
            user =
                    users.saveAndFlush(
                            new User(
                                    UUID.randomUUID(),
                                    name.trim(),
                                    normalized,
                                    encoder.encode(password)));
        } catch (DataIntegrityViolationException ex) {
            throw new SignupException(HttpStatus.CONFLICT, "Email already exists");
        }
        if (users.count() == 1) {
            jobs.findByUserIsNull()
                    .forEach(
                            job -> {
                                job.setUser(user);
                                jobs.save(job);
                            });
        }
        return user;
    }

    public User find(String email) {
        return users.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UsernameNotFoundException(email));
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        User user = find(email);
        return org.springframework.security.core.userdetails.User.withUsername(user.getEmail())
                .password(user.getPasswordHash())
                .roles("USER")
                .build();
    }
}
