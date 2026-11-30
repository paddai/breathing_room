package com.breathingroom.backend.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** A person who signed up. The password is stored only as a BCrypt hash. */
@Entity
@Table(name = "app_user")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false, length = 254)
    private String email;

    @Column(nullable = false, length = 100)
    private String passwordHash;

    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(length = 60)
    private String displayName;

    // ---- Role, account switch and 2FA. All nullable, so rows created before these existed keep working (null means CUSTOMER / enabled / no 2FA). ----
    @Column(length = 20)
    private String role;

    private Boolean enabled;

    private Boolean twoFactorEnabled;

    /** The 2FA setup key, encrypted with AES-GCM. Never the plain key. */
    @Column(length = 400)
    private String twoFactorSecret;

    /** A key shown during setup but not confirmed yet (also encrypted). */
    @Column(length = 400)
    private String twoFactorPendingSecret;

    /** Newest 30-second step already accepted, so the same code cannot be used twice. */
    private Long twoFactorLastStep;

    /** BCrypt hashes of the unused recovery codes, separated by commas. */
    @Column(length = 1200)
    private String recoveryCodeHashes;

    private LocalDateTime lastLoginAt;

    public AppUser() {}

    public String getRole() { return role == null || role.isBlank() ? "CUSTOMER" : role; }
    public void setRole(String role) { this.role = role; }
    public boolean isEnabled() { return enabled == null || enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public boolean isTwoFactorEnabled() { return twoFactorEnabled != null && twoFactorEnabled; }
    public void setTwoFactorEnabled(boolean twoFactorEnabled) { this.twoFactorEnabled = twoFactorEnabled; }
    public String getTwoFactorSecret() { return twoFactorSecret; }
    public void setTwoFactorSecret(String twoFactorSecret) { this.twoFactorSecret = twoFactorSecret; }
    public String getTwoFactorPendingSecret() { return twoFactorPendingSecret; }
    public void setTwoFactorPendingSecret(String twoFactorPendingSecret) { this.twoFactorPendingSecret = twoFactorPendingSecret; }
    public long getTwoFactorLastStep() { return twoFactorLastStep == null ? -1 : twoFactorLastStep; }
    public void setTwoFactorLastStep(long twoFactorLastStep) { this.twoFactorLastStep = twoFactorLastStep; }
    public String getRecoveryCodeHashes() { return recoveryCodeHashes; }
    public void setRecoveryCodeHashes(String recoveryCodeHashes) { this.recoveryCodeHashes = recoveryCodeHashes; }
    public LocalDateTime getLastLoginAt() { return lastLoginAt; }
    public void setLastLoginAt(LocalDateTime lastLoginAt) { this.lastLoginAt = lastLoginAt; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
