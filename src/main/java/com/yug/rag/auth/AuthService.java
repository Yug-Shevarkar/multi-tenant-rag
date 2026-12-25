package com.yug.rag.auth;

import com.yug.rag.tenant.Tenant;
import com.yug.rag.tenant.TenantRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

@Service
public class AuthService {

    private final TenantRepository tenants;
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final JwtEncoder jwtEncoder;
    private final long expiryMinutes;

    public AuthService(TenantRepository tenants, UserRepository users, PasswordEncoder passwords,
                       JwtEncoder jwtEncoder, @Value("${app.jwt.expiry-minutes}") long expiryMinutes) {
        this.tenants = tenants;
        this.users = users;
        this.passwords = passwords;
        this.jwtEncoder = jwtEncoder;
        this.expiryMinutes = expiryMinutes;
    }

    @Transactional
    public Tenant register(String tenantName, String slug, String email, String password) {
        if (tenants.existsBySlug(slug)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tenant slug already taken");
        }
        Tenant tenant = tenants.save(new Tenant(tenantName, slug));
        users.save(new AppUser(tenant.getId(), email.toLowerCase(Locale.ROOT), passwords.encode(password)));
        return tenant;
    }

    public String login(String slug, String email, String password) {
        AppUser user = tenants.findBySlug(slug)
                .flatMap(t -> users.findByTenantIdAndEmail(t.getId(), email.toLowerCase(Locale.ROOT)))
                .filter(u -> passwords.matches(password, u.getPasswordHash()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));

        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(user.getId().toString())
                .claim("tenant_id", user.getTenantId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofMinutes(expiryMinutes)))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}