package com.yug.rag.auth;

import com.yug.rag.tenant.Tenant;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class AuthController {

    public record RegisterRequest(
            @NotBlank @Size(max = 100) String tenantName,
            @NotBlank @Size(max = 50) @Pattern(regexp = "[a-z0-9-]+") String slug,
            @NotBlank @Email @Size(max = 150) String email,
            @NotBlank @Size(min = 8, max = 72) String password) {
    }

    public record LoginRequest(@NotBlank String slug, @NotBlank String email, @NotBlank String password) {
    }

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> register(@Valid @RequestBody RegisterRequest request) {
        Tenant tenant = auth.register(request.tenantName(), request.slug(), request.email(), request.password());
        return Map.of("tenantId", tenant.getId().toString(), "slug", tenant.getSlug());
    }

    @PostMapping("/auth/login")
    public Map<String, String> login(@Valid @RequestBody LoginRequest request) {
        return Map.of("token", auth.login(request.slug(), request.email(), request.password()));
    }

    @GetMapping("/me")
    public Map<String, String> me(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("userId", jwt.getSubject(), "tenantId", jwt.getClaimAsString("tenant_id"));
    }
}