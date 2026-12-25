package com.yug.rag.auth;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "users")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tenant_id")
    private UUID tenantId;
    private String email;

    @Column(name = "password_hash")
    private String passwordHash;

    protected AppUser() {
    }

    public AppUser(UUID tenantId, String email, String passwordHash) {
        this.tenantId = tenantId;
        this.email = email;
        this.passwordHash = passwordHash;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getPasswordHash() {
        return passwordHash;
    }
}