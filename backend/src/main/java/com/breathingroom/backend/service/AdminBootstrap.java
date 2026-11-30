package com.breathingroom.backend.service;

import com.breathingroom.backend.logic.EventTypes;
import com.breathingroom.backend.logic.PasswordPolicy;
import com.breathingroom.backend.logic.Roles;
import com.breathingroom.backend.model.AppUser;
import com.breathingroom.backend.repository.AppUserRepository;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates the first administrator at startup from ADMIN_EMAIL and ADMIN_INITIAL_PASSWORD (backend/.env, never in Git).
 *  - Nobody can become an administrator through sign-up or the website.
 *  - An existing password is never overwritten. If the email already has an account it is promoted to administrator.
 *  - The password is never logged. Remove ADMIN_INITIAL_PASSWORD from .env after the first start.
 *  - The new administrator must set up two-factor sign-in on first login.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final SecurityEventService events;
    private final String email;
    private final String password;

    public AdminBootstrap(AppUserRepository users, PasswordEncoder encoder, SecurityEventService events,
                          @Value("${app.admin.email:}") String email, @Value("${app.admin.password:}") String password) {
        this.users = users;
        this.encoder = encoder;
        this.events = events;
        this.email = PasswordPolicy.normalizeEmail(email);
        this.password = password == null ? "" : password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!email.isEmpty()) {
            if (!PasswordPolicy.validEmail(email)) {
                log.warn("ADMIN_EMAIL is not a valid email address, so no administrator was created.");
            } else {
                Optional<AppUser> existing = users.findByEmail(email);
                if (existing.isPresent()) {
                    AppUser u = existing.get();
                    if (!Roles.isAdmin(u.getRole())) {
                        u.setRole(Roles.ADMIN);
                        users.save(u);
                        events.record(EventTypes.ADMIN_BOOTSTRAPPED, u.getId(), u.getEmail(), "startup", "Existing account promoted to administrator from server settings");
                        log.info("Account {} was promoted to administrator.", email);
                    }
                } else if (password.isEmpty()) {
                    log.warn("ADMIN_EMAIL is set but ADMIN_INITIAL_PASSWORD is empty, so no administrator was created.");
                } else {
                    Optional<String> problem = PasswordPolicy.validate(password, email);
                    if (problem.isPresent()) {
                        log.warn("ADMIN_INITIAL_PASSWORD was not accepted: {} No administrator was created.", problem.get());
                    } else {
                        AppUser u = new AppUser();
                        u.setEmail(email);
                        u.setRole(Roles.ADMIN);
                        u.setPasswordHash(encoder.encode(password));
                        u = users.save(u);
                        events.record(EventTypes.ADMIN_BOOTSTRAPPED, u.getId(), u.getEmail(), "startup", "Administrator created from server settings");
                        log.info("Administrator account {} was created. Remove ADMIN_INITIAL_PASSWORD from backend/.env now.", email);
                    }
                }
            }
        }
        if (users.countByRole(Roles.ADMIN) == 0) {
            log.warn("There is no administrator account. Set ADMIN_EMAIL and ADMIN_INITIAL_PASSWORD in backend/.env and restart to create one.");
        }
    }
}
