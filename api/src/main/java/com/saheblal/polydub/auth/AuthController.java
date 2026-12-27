package com.saheblal.polydub.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService service;
    private final AuthenticationManager manager;

    private final CsrfTokenRepository tokens;

    public AuthController(
            AuthService service, AuthenticationManager manager, CsrfTokenRepository tokens) {
        this.service = service;
        this.manager = manager;
        this.tokens = tokens;
    }

    public record Signup(
            @NotBlank @Size(max = 120) String name,
            @Email @NotBlank @Size(max = 320) String email,
            @NotBlank @Size(min = 8, max = 72) String password) {}

    public record Login(@Email @NotBlank String email, @NotBlank String password) {}

    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> signup(
            @Valid @RequestBody Signup request,
            HttpServletRequest http,
            HttpServletResponse response) {
        User user = service.signup(request.name(), request.email(), request.password());
        authenticate(user.getEmail(), request.password(), http, response);
        return me(user);
    }

    @PostMapping("/login")
    public Map<String, Object> login(
            @Valid @RequestBody Login request,
            HttpServletRequest http,
            HttpServletResponse response) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        authenticate(email, request.password(), http, response);
        return me(service.find(email));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request) {
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }

    @GetMapping("/me")
    public Map<String, Object> me() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return me(service.find(auth.getName()));
    }

    private void authenticate(
            String email,
            String password,
            HttpServletRequest request,
            HttpServletResponse response) {
        Authentication auth =
                manager.authenticate(new UsernamePasswordAuthenticationToken(email, password));
        request.getSession(true);
        request.changeSessionId();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        new HttpSessionSecurityContextRepository().saveContext(context, request, response);
        tokens.saveToken(tokens.generateToken(request), request, response);
    }

    private Map<String, Object> me(User user) {
        return Map.of("id", user.getId(), "name", user.getName(), "email", user.getEmail());
    }
}
