package com.breathingroom.backend.service;

import com.breathingroom.backend.dto.Dtos;
import com.breathingroom.backend.logic.AuthMessages;
import com.breathingroom.backend.logic.EventTypes;
import com.breathingroom.backend.logic.LoginThrottle;
import com.breathingroom.backend.logic.PasswordPolicy;
import com.breathingroom.backend.logic.Roles;
import com.breathingroom.backend.logic.SecurityMessages;
import com.breathingroom.backend.logic.TokenService;
import com.breathingroom.backend.model.AppUser;
import com.breathingroom.backend.repository.AppUserRepository;
import com.breathingroom.backend.repository.UserAvatarRepository;
import com.breathingroom.backend.validation.FieldValidationException;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Sign up, sign in, and delete account. Passwords are never stored or logged, only BCrypt hashes.
 * New accounts are always CUSTOMER accounts; the role can never be chosen by the person signing up.
 * Sign-in is two steps when 2FA applies (see TwoFactorService). Every outcome is written to the security log.
 */
@Service
public class AuthService {

    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final TokenService tokens;
    private final LoginThrottle throttle;
    private final DemoDataService data;
    private final UserAvatarRepository avatars;
    private final TwoFactorService twoFactor;
    private final SecurityEventService events;
    private final String dummyHash;

    public AuthService(AppUserRepository users, PasswordEncoder encoder, TokenService tokens, LoginThrottle throttle, DemoDataService data,
                       UserAvatarRepository avatars, TwoFactorService twoFactor, SecurityEventService events) {
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
        this.throttle = throttle;
        this.data = data;
        this.avatars = avatars;
        this.twoFactor = twoFactor;
        this.events = events;
        this.dummyHash = encoder.encode("timing-protection-only"); // so unknown emails take as long as real ones
    }

    @Transactional
    public Dtos.AuthResponse register(Dtos.AuthRequest req, String ip) {
        String email = PasswordPolicy.normalizeEmail(req == null ? null : req.email());
        if (!PasswordPolicy.validEmail(email)) throw new FieldValidationException(Map.of("email", "Enter a valid email address."));
        Optional<String> problem = PasswordPolicy.validate(req.password(), email);
        if (problem.isPresent()) throw new FieldValidationException(Map.of("password", problem.get()));
        if (users.existsByEmail(email)) {
            // 409 Conflict, with the message attached to the email box so the sign-up screen can show it there.
            throw new FieldValidationException(409, Map.of("email", AuthMessages.EMAIL_TAKEN));
        }

        AppUser u = new AppUser();
        u.setEmail(email);
        u.setRole(Roles.CUSTOMER); // always, whatever the request says
        u.setPasswordHash(encoder.encode(req.password()));
        u.setLastLoginAt(LocalDateTime.now());
        u = users.save(u);
        events.record(EventTypes.REGISTERED, u.getId(), u.getEmail(), ip, "New customer account");
        if (twoFactor.isRequiredFor(u)) return twoFactor.challengeFor(u); // only when the server requires 2FA for customers
        return AuthResponses.session(u, tokens);
    }

    public Dtos.AuthResponse login(Dtos.AuthRequest req, String ip) {
        String email = PasswordPolicy.normalizeEmail(req == null ? null : req.email());
        String password = req == null || req.password() == null ? "" : req.password();
        if (throttle.isLocked(email)) {
            events.record(EventTypes.LOGIN_LOCKED, null, EventTypes.maskEmail(email), ip, "Sign-in paused after repeated failures");
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many tries. Please wait about 10 minutes and try again.");
        }
        Optional<AppUser> found = users.findByEmail(email);
        boolean ok = encoder.matches(password, found.map(AppUser::getPasswordHash).orElse(dummyHash)) && found.isPresent();
        if (!ok) {
            throttle.recordFailure(email);
            events.record(EventTypes.LOGIN_FAILED, found.map(AppUser::getId).orElse(null),
                    found.isPresent() ? email : EventTypes.maskEmail(email), ip, found.isPresent() ? "Wrong password" : "Unknown email");
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
        }
        AppUser u = found.get();
        throttle.reset(email);
        if (!u.isEnabled()) {
            events.record(EventTypes.LOGIN_BLOCKED, u.getId(), u.getEmail(), ip, "Account is turned off");
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, SecurityMessages.ACCOUNT_DISABLED);
        }
        if (twoFactor.needsSecondStep(u)) return twoFactor.challengeFor(u); // password only proves step one

        u.setLastLoginAt(LocalDateTime.now());
        users.save(u);
        events.record(EventTypes.LOGIN_SUCCESS, u.getId(), u.getEmail(), ip, "Signed in");
        return AuthResponses.session(u, tokens);
    }

    public Dtos.UserDto me(Long userId) {
        AppUser u = users.findById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, SecurityMessages.SIGN_IN_AGAIN));
        return AuthResponses.user(u);
    }

    /** Permanently deletes the account and every row it owns. Requires the password again. Administrator accounts cannot be deleted here. */
    @Transactional
    public void deleteAccount(Long userId, String password, String ip) {
        AppUser u = users.findById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, SecurityMessages.SIGN_IN_AGAIN));
        if (Roles.isAdmin(u.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator accounts cannot be deleted from the app.");
        }
        if (password == null || !encoder.matches(password, u.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "That password is not correct.");
        }
        String email = u.getEmail();
        data.reset(userId);
        avatars.findById(userId).ifPresent(avatars::delete);
        users.delete(u);
        events.record(EventTypes.ACCOUNT_DELETED, null, EventTypes.maskEmail(email), ip, "Customer deleted their own account");
    }
}
