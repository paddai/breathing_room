package com.breathingroom.backend.service;

import com.breathingroom.backend.dto.Dtos;
import com.breathingroom.backend.dto.SecurityDtos;
import com.breathingroom.backend.logic.EventTypes;
import com.breathingroom.backend.logic.LabMode;
import com.breathingroom.backend.logic.RequestMetrics;
import com.breathingroom.backend.logic.Roles;
import com.breathingroom.backend.model.AppUser;
import com.breathingroom.backend.model.SecurityEvent;
import com.breathingroom.backend.repository.AppUserRepository;
import com.breathingroom.backend.repository.SecurityEventRepository;
import com.breathingroom.backend.security.TwoFactorVault;
import java.lang.management.ManagementFactory;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Everything the administrator screens need. Administrators see ACCOUNT information only (email, role, status, 2FA on/off, sign-in history).
 * They can never see anyone's paycheck, expenses, debts, goals or advisor questions, and they cannot change other administrators.
 */
@Service
public class AdminService {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int MAX_ROWS = 500;

    private final AppUserRepository users;
    private final SecurityEventRepository eventRepo;
    private final SecurityEventService events;
    private final RequestMetrics metrics;
    private final LabService lab;
    private final AdvisorService advisor;
    private final TwoFactorVault vault;
    private final boolean jwtSecretSet;
    private final boolean requireTwoFactorForCustomers;
    private final boolean rateLimitEnabled;
    private final int apiPerMinute;
    private final int authPerMinute;
    private final int retentionDays;
    private final String corsOrigins;

    public AdminService(AppUserRepository users, SecurityEventRepository eventRepo, SecurityEventService events, RequestMetrics metrics,
                        LabService lab, AdvisorService advisor, TwoFactorVault vault,
                        @Value("${app.security.jwt-secret:}") String jwtSecret,
                        @Value("${app.security.require-2fa-for-customers:false}") boolean requireTwoFactorForCustomers,
                        @Value("${app.security.rate-limit.enabled:true}") boolean rateLimitEnabled,
                        @Value("${app.security.rate-limit.api-per-minute:240}") int apiPerMinute,
                        @Value("${app.security.rate-limit.auth-per-minute:20}") int authPerMinute,
                        @Value("${app.security.event-retention-days:90}") int retentionDays,
                        @Value("${app.cors.allowed-origins:}") String corsOrigins) {
        this.users = users;
        this.eventRepo = eventRepo;
        this.events = events;
        this.metrics = metrics;
        this.lab = lab;
        this.advisor = advisor;
        this.vault = vault;
        this.jwtSecretSet = jwtSecret != null && !jwtSecret.isBlank();
        this.requireTwoFactorForCustomers = requireTwoFactorForCustomers;
        this.rateLimitEnabled = rateLimitEnabled;
        this.apiPerMinute = apiPerMinute;
        this.authPerMinute = authPerMinute;
        this.retentionDays = retentionDays;
        this.corsOrigins = corsOrigins;
    }

    // ------------------------------------------------------------------ overview

    public SecurityDtos.AdminOverview overview() {
        LocalDateTime day = LocalDateTime.now().minusHours(24);
        long total = users.count();
        long admins = users.countByRole(Roles.ADMIN);
        return new SecurityDtos.AdminOverview(total, total - admins, admins, users.countByEnabledFalse(), users.countByTwoFactorEnabledTrue(),
                users.countByCreatedAtAfter(LocalDateTime.now().minusDays(7)),
                eventRepo.countByTypeAndCreatedAtAfter(EventTypes.LOGIN_SUCCESS, day),
                eventRepo.countByTypeAndCreatedAtAfter(EventTypes.LOGIN_FAILED, day),
                eventRepo.countByTypeAndCreatedAtAfter(EventTypes.LOGIN_LOCKED, day) + eventRepo.countByTypeAndCreatedAtAfter(EventTypes.MFA_LOCKED, day),
                eventRepo.countByTypeAndCreatedAtAfter(EventTypes.RATE_LIMITED, day),
                eventRepo.countByCreatedAtAfter(day), lab.enabledAtStart());
    }

    // ------------------------------------------------------------------ accounts

    public List<SecurityDtos.AdminUserRow> listUsers() {
        return users.findAll(PageRequest.of(0, MAX_ROWS, Sort.by(Sort.Direction.DESC, "createdAt"))).getContent().stream()
                .map(u -> new SecurityDtos.AdminUserRow(u.getId(), u.getEmail(), u.getDisplayName(), u.getRole(), u.isEnabled(), u.isTwoFactorEnabled(),
                        format(u.getCreatedAt()), format(u.getLastLoginAt())))
                .toList();
    }

    @Transactional
    public void setEnabled(Long actorId, Long targetId, boolean enabled, String ip) {
        AppUser target = customer(targetId);
        target.setEnabled(enabled);
        users.save(target);
        events.record(EventTypes.ADMIN_ACTION, target.getId(), target.getEmail(), ip,
                (enabled ? "Account turned on" : "Account turned off") + " by administrator #" + actorId);
    }

    @Transactional
    public void resetTwoFactor(Long actorId, Long targetId, String ip) {
        AppUser target = customer(targetId);
        TwoFactorService.clear(target);
        users.save(target);
        events.record(EventTypes.MFA_RESET, target.getId(), target.getEmail(), ip, "Two-factor reset by administrator #" + actorId);
    }

    /** Administrators change customer accounts only. Another administrator (or yourself) can only be changed directly in the database. */
    private AppUser customer(Long id) {
        AppUser u = users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "That account was not found."));
        if (Roles.isAdmin(u.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator accounts cannot be changed from this screen.");
        }
        return u;
    }

    // ------------------------------------------------------------------ logs

    public List<SecurityDtos.EventRow> loginActivity(int limit) {
        return rows(eventRepo.findByTypeInOrderByCreatedAtDesc(EventTypes.LOGIN_ACTIVITY, page(limit)));
    }

    public List<SecurityDtos.EventRow> securityEvents(String type, int limit) {
        if (type != null && !type.isBlank()) {
            if (!EventTypes.SECURITY.contains(type)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown event type.");
            return rows(eventRepo.findByTypeOrderByCreatedAtDesc(type, page(limit)));
        }
        return rows(eventRepo.findByTypeInOrderByCreatedAtDesc(EventTypes.SECURITY, page(limit)));
    }

    private static PageRequest page(int limit) {
        return PageRequest.of(0, Math.max(1, Math.min(MAX_ROWS, limit)));
    }

    private static List<SecurityDtos.EventRow> rows(List<SecurityEvent> list) {
        return list.stream().map(e -> new SecurityDtos.EventRow(e.getId(), format(e.getCreatedAt()), e.getType(), e.getEmail(), e.getIp(), e.getDetail())).toList();
    }

    private static String format(LocalDateTime t) {
        return t == null ? null : TIME.format(t);
    }

    // ------------------------------------------------------------------ system

    public SecurityDtos.SystemStatus system() {
        long started = System.nanoTime();
        boolean dbOk = true;
        long count = 0;
        try {
            count = users.count();
        } catch (RuntimeException e) {
            dbOk = false;
        }
        long ms = (System.nanoTime() - started) / 1_000_000;
        Runtime rt = Runtime.getRuntime();
        Dtos.AiStatus ai = advisor.status();
        return new SecurityDtos.SystemStatus(System.getProperty("java.version"), ManagementFactory.getRuntimeMXBean().getUptime() / 1000,
                (rt.totalMemory() - rt.freeMemory()) / 1_048_576, rt.maxMemory() / 1_048_576,
                new SecurityDtos.DatabaseStatus(dbOk, ms, count),
                new SecurityDtos.AiInfo(ai.configured(), ai.provider(), ai.model()),
                new SecurityDtos.SecuritySettings(jwtSecretSet, vault.ready(), requireTwoFactorForCustomers, rateLimitEnabled, apiPerMinute,
                        authPerMinute, retentionDays, corsOrigins),
                lab.mode().name(), metrics.snapshot());
    }

    public Dtos.AiTestResult testAi() {
        return advisor.testConnection();
    }

    // ------------------------------------------------------------------ lab

    public SecurityDtos.LabStatus lab(boolean localRequest) {
        return new SecurityDtos.LabStatus(lab.mode().name(), lab.enabledAtStart(), localRequest, lab.simulator().snapshot(lab.mode()),
                "node scripts/security-lab/lab-load.mjs");
    }

    public SecurityDtos.LabStatus switchLabMode(Long actorId, String modeText, boolean localRequest, String ip) {
        if (!localRequest) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The security lab can only be changed from the computer the backend runs on.");
        LabMode wanted = LabMode.parse(modeText);
        LabMode now = lab.switchMode(wanted);
        events.record(EventTypes.LAB_MODE_CHANGED, actorId, null, ip, "Security lab switched to " + now);
        return lab(true);
    }

    public SecurityDtos.LabStatus resetLab(boolean localRequest) {
        if (!localRequest) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The security lab can only be changed from the computer the backend runs on.");
        lab.simulator().reset();
        return lab(true);
    }
}
