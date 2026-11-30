package com.breathingroom.backend.service;

import com.breathingroom.backend.dto.Dtos;
import com.breathingroom.backend.dto.SecurityDtos;
import com.breathingroom.backend.logic.Base32;
import com.breathingroom.backend.logic.EventTypes;
import com.breathingroom.backend.logic.LoginThrottle;
import com.breathingroom.backend.logic.RecoveryCodes;
import com.breathingroom.backend.logic.Roles;
import com.breathingroom.backend.logic.SecurityMessages;
import com.breathingroom.backend.logic.TokenService;
import com.breathingroom.backend.logic.Totp;
import com.breathingroom.backend.model.AppUser;
import com.breathingroom.backend.repository.AppUserRepository;
import com.breathingroom.backend.security.TwoFactorVault;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Two-factor sign-in with an authenticator app (TOTP, RFC 6238).
 *  - Administrators MUST use it. Customers may turn it on (or the server can require it with REQUIRE_2FA_FOR_CUSTOMERS=true).
 *  - The setup key is stored AES-GCM encrypted; recovery codes are stored only as BCrypt hashes.
 *  - A code works once (replay protection), wrong codes are throttled, and nothing secret is ever logged.
 *  - If the server has no encryption key, 2FA "fails closed": people who need it cannot sign in until the key is set.
 */
@Service
public class TwoFactorService {

    private static final String ISSUER = "Breathing Room";
    private static final int RECOVERY_CODES = 8;
    private static final int WINDOW_STEPS = 1;

    private final AppUserRepository users;
    private final TwoFactorVault vault;
    private final TokenService tokens;
    private final PasswordEncoder encoder;
    private final LoginThrottle throttle;
    private final SecurityEventService events;
    private final boolean requireForCustomers;

    public TwoFactorService(AppUserRepository users, TwoFactorVault vault, TokenService tokens, PasswordEncoder encoder, LoginThrottle throttle,
                            SecurityEventService events, @Value("${app.security.require-2fa-for-customers:false}") boolean requireForCustomers) {
        this.users = users;
        this.vault = vault;
        this.tokens = tokens;
        this.encoder = encoder;
        this.throttle = throttle;
        this.events = events;
        this.requireForCustomers = requireForCustomers;
    }

    // ------------------------------------------------------------------ rules

    public boolean isRequiredFor(AppUser u) {
        return Roles.isAdmin(u.getRole()) || requireForCustomers;
    }

    public boolean needsSecondStep(AppUser u) {
        return u.isTwoFactorEnabled() || isRequiredFor(u);
    }

    /** After a correct password: ask for the code, or (if 2FA is required but not set up yet) send the person to setup. */
    public Dtos.AuthResponse challengeFor(AppUser u) {
        if (!vault.ready()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, SecurityMessages.TWOFA_NEEDS_KEY);
        return u.isTwoFactorEnabled() ? AuthResponses.needsCode(u, tokens) : AuthResponses.needsSetup(u, tokens);
    }

    public SecurityDtos.TwoFactorStatus status(Long userId) {
        AppUser u = load(userId);
        return new SecurityDtos.TwoFactorStatus(u.isTwoFactorEnabled(), isRequiredFor(u), hashes(u).size(), vault.ready());
    }

    // ------------------------------------------------------------------ the second step of sign-in

    @Transactional
    public Dtos.AuthResponse verifyLogin(String challengeToken, String code, String ip) {
        long userId = tokens.verifyTyped(challengeToken, TokenService.MFA)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, SecurityMessages.CHALLENGE_EXPIRED));
        AppUser u = load(userId);
        if (!u.isEnabled()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, SecurityMessages.ACCOUNT_DISABLED);
        if (!u.isTwoFactorEnabled()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, SecurityMessages.CHALLENGE_EXPIRED);
        checkCode(u, code, ip, true);
        finishSignIn(u, ip);
        return AuthResponses.session(u, tokens);
    }

    // ------------------------------------------------------------------ setup

    /** Makes a new secret and keeps it (encrypted) as "pending" until the person proves their app shows the right codes. */
    @Transactional
    public SecurityDtos.SetupStartResponse startSetup(Long userId) {
        AppUser u = load(userId);
        if (!vault.ready()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, SecurityMessages.TWOFA_NEEDS_KEY);
        if (u.isTwoFactorEnabled()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Two-factor sign-in is already turned on.");
        String secret = Base32.encode(Totp.newSecret());
        u.setTwoFactorPendingSecret(vault.seal(secret));
        users.save(u);
        return new SecurityDtos.SetupStartResponse(secret, Totp.otpauthUri(ISSUER, u.getEmail(), secret), ISSUER, u.getEmail());
    }

    /** @param finishesSignIn true when this setup was part of signing in (administrators), so a session is returned */
    @Transactional
    public SecurityDtos.SetupConfirmResponse confirmSetup(Long userId, String code, boolean finishesSignIn, String ip) {
        AppUser u = load(userId);
        if (!u.isEnabled()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, SecurityMessages.ACCOUNT_DISABLED);
        if (u.isTwoFactorEnabled()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Two-factor sign-in is already turned on.");
        String key = "2fa:" + u.getId();
        if (throttle.isLocked(key)) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, SecurityMessages.CODE_LOCKED);
        String pending = u.getTwoFactorPendingSecret();
        Optional<String> secret = pending == null ? Optional.empty() : vault.open(pending);
        if (secret.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start the setup again to get a new key.");

        long step = Totp.verify(Base32.decode(secret.get()), code, Instant.now().getEpochSecond(), WINDOW_STEPS, -1);
        if (step < 0) {
            throttle.recordFailure(key);
            events.record(EventTypes.MFA_FAILED, u.getId(), u.getEmail(), ip, "Wrong code during setup");
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, SecurityMessages.BAD_CODE);
        }
        throttle.reset(key);

        List<String> plainCodes = RecoveryCodes.generate(RECOVERY_CODES);
        u.setTwoFactorSecret(pending);
        u.setTwoFactorPendingSecret(null);
        u.setTwoFactorEnabled(true);
        u.setTwoFactorLastStep(step);
        u.setRecoveryCodeHashes(hashAll(plainCodes));
        users.save(u);
        events.record(EventTypes.MFA_ENROLLED, u.getId(), u.getEmail(), ip, "Two-factor sign-in turned on");

        Dtos.AuthResponse session = null;
        if (finishesSignIn) {
            finishSignIn(u, ip);
            session = AuthResponses.session(u, tokens);
        }
        return new SecurityDtos.SetupConfirmResponse(plainCodes, session);
    }

    // ------------------------------------------------------------------ manage

    /** Customers only. Needs the password AND a current code, so a stolen session cannot switch 2FA off. */
    @Transactional
    public void disable(Long userId, String password, String code, String ip) {
        AppUser u = load(userId);
        if (isRequiredFor(u)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, SecurityMessages.ADMIN_MUST_KEEP_2FA);
        if (!u.isTwoFactorEnabled()) return;
        if (password == null || !encoder.matches(password, u.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "That password is not correct.");
        }
        checkCode(u, code, ip, false);
        clear(u);
        users.save(u);
        events.record(EventTypes.MFA_DISABLED, u.getId(), u.getEmail(), ip, "Two-factor sign-in turned off by the account owner");
    }

    /** New recovery codes replace the old ones. Needs a current code. */
    @Transactional
    public SecurityDtos.RecoveryCodesResponse regenerateRecoveryCodes(Long userId, String code, String ip) {
        AppUser u = load(userId);
        if (!u.isTwoFactorEnabled()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Turn on two-factor sign-in first.");
        checkCode(u, code, ip, false);
        List<String> plainCodes = RecoveryCodes.generate(RECOVERY_CODES);
        u.setRecoveryCodeHashes(hashAll(plainCodes));
        users.save(u);
        return new SecurityDtos.RecoveryCodesResponse(plainCodes);
    }

    /** Used by an administrator to help a customer who lost both their phone and their recovery codes. */
    public static void clear(AppUser u) {
        u.setTwoFactorEnabled(false);
        u.setTwoFactorSecret(null);
        u.setTwoFactorPendingSecret(null);
        u.setTwoFactorLastStep(-1);
        u.setRecoveryCodeHashes(null);
    }

    // ------------------------------------------------------------------ internals

    private AppUser load(Long userId) {
        return users.findById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, SecurityMessages.SIGN_IN_AGAIN));
    }

    private void finishSignIn(AppUser u, String ip) {
        u.setLastLoginAt(LocalDateTime.now());
        users.save(u);
        events.record(EventTypes.LOGIN_SUCCESS, u.getId(), u.getEmail(), ip, "Signed in with two-factor");
    }

    private static List<String> hashes(AppUser u) {
        String h = u.getRecoveryCodeHashes();
        return h == null || h.isBlank() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(h.split(",")));
    }

    private String hashAll(List<String> plainCodes) {
        List<String> out = new ArrayList<>();
        for (String c : plainCodes) out.add(encoder.encode(RecoveryCodes.normalize(c)));
        return String.join(",", out);
    }

    /**
     * Accepts either a 6-digit app code or an unused recovery code. Wrong tries are throttled per account.
     * @param loginStep true while signing in (writes the login events)
     */
    private void checkCode(AppUser u, String code, String ip, boolean loginStep) {
        String key = "2fa:" + u.getId();
        if (throttle.isLocked(key)) {
            events.record(EventTypes.MFA_LOCKED, u.getId(), u.getEmail(), ip, "Too many wrong codes");
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, SecurityMessages.CODE_LOCKED);
        }
        boolean ok = false;
        if (RecoveryCodes.looksLikeRecoveryCode(code)) {
            ok = useRecoveryCode(u, RecoveryCodes.normalize(code), ip);
        } else {
            Optional<String> secret = vault.open(u.getTwoFactorSecret());
            if (secret.isPresent()) {
                long step = Totp.verify(Base32.decode(secret.get()), code, Instant.now().getEpochSecond(), WINDOW_STEPS, u.getTwoFactorLastStep());
                if (step >= 0) {
                    u.setTwoFactorLastStep(step);
                    users.save(u);
                    ok = true;
                }
            }
        }
        if (!ok) {
            throttle.recordFailure(key);
            events.record(EventTypes.MFA_FAILED, u.getId(), u.getEmail(), ip, loginStep ? "Wrong code at sign-in" : "Wrong code");
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, SecurityMessages.BAD_CODE);
        }
        throttle.reset(key);
        if (loginStep) events.record(EventTypes.MFA_SUCCESS, u.getId(), u.getEmail(), ip, "Code accepted");
    }

    private boolean useRecoveryCode(AppUser u, String normalized, String ip) {
        List<String> list = hashes(u);
        for (int i = 0; i < list.size(); i++) {
            if (encoder.matches(normalized, list.get(i))) {
                list.remove(i);
                u.setRecoveryCodeHashes(list.isEmpty() ? null : String.join(",", list));
                users.save(u);
                events.record(EventTypes.RECOVERY_USED, u.getId(), u.getEmail(), ip, "A recovery code was used (" + list.size() + " left)");
                return true;
            }
        }
        return false;
    }
}
