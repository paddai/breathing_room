package com.breathingroom.backend.dto;

import com.breathingroom.backend.logic.LabSimulator;
import com.breathingroom.backend.logic.RequestMetrics;
import java.util.List;

/** Data shapes for two-factor sign-in and the administrator screens. None of them carry passwords, secrets stored in the database, or financial data. */
public final class SecurityDtos {

    private SecurityDtos() {}

    // ---- 2FA ----
    public record CodeRequest(String challengeToken, String code) {}

    public record SetupStartRequest(String challengeToken) {}

    /** The secret is shown once, during setup, so it can be typed into an authenticator app. It is never logged. */
    public record SetupStartResponse(String secret, String otpauthUri, String issuer, String account) {}

    public record SetupConfirmRequest(String challengeToken, String code) {}

    /** recoveryCodes are shown once. session is set only when setup finished a sign-in (administrators). */
    public record SetupConfirmResponse(List<String> recoveryCodes, Dtos.AuthResponse session) {}

    public record DisableRequest(String password, String code) {}

    public record RegenerateRequest(String code) {}

    public record RecoveryCodesResponse(List<String> recoveryCodes) {}

    public record TwoFactorStatus(boolean enabled, boolean required, int recoveryCodesLeft, boolean serverReady) {}

    // ---- Administrator ----
    public record AdminUserRow(Long id, String email, String displayName, String role, boolean enabled, boolean twoFactorEnabled,
                               String createdAt, String lastLoginAt) {}

    public record EventRow(Long id, String time, String type, String email, String ip, String detail) {}

    public record AdminOverview(long totalUsers, long customers, long administrators, long turnedOff, long twoFactorOn, long newUsersLast7Days,
                                long successfulLoginsLast24h, long failedLoginsLast24h, long lockoutsLast24h, long rateLimitedLast24h,
                                long securityEventsLast24h, boolean labEnabled) {}

    public record DatabaseStatus(boolean ok, long millis, long users) {}

    public record AiInfo(boolean keyConfigured, String provider, String model) {}

    public record SecuritySettings(boolean jwtSecretSet, boolean twoFactorKeyReady, boolean requireTwoFactorForCustomers, boolean rateLimitEnabled,
                                   int apiRequestsPerMinute, int authRequestsPerMinute, int eventRetentionDays, String corsOrigins) {}

    public record SystemStatus(String javaVersion, long uptimeSeconds, long memoryUsedMb, long memoryMaxMb, DatabaseStatus database, AiInfo ai,
                               SecuritySettings security, String labMode, RequestMetrics.Snapshot requests) {}

    public record LabStatus(String mode, boolean enabledAtStart, boolean localRequest, LabSimulator.Snapshot simulation, String howToRun) {}

    public record LabModeRequest(String mode) {}
}
