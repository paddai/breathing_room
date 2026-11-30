package com.breathingroom.backend.security;

import com.breathingroom.backend.logic.LoginThrottle;
import com.breathingroom.backend.logic.RateLimiter;
import com.breathingroom.backend.logic.RequestMetrics;
import com.breathingroom.backend.logic.SecretBox;
import com.breathingroom.backend.logic.TokenService;
import com.breathingroom.backend.repository.AppUserRepository;
import com.breathingroom.backend.service.SecurityEventService;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;

/**
 * The rules of the front door:
 *  - public: register, login, the 2FA sign-in steps (each checks its own short-lived challenge token), /api/health, and the lab pages
 *    (which answer 404 unless the lab is on, and 403 unless the request comes from this computer),
 *  - /api/admin/** needs role ADMIN,
 *  - /api/auth/** (me, 2FA settings, delete-account) and /api/profile/** need any signed-in account,
 *  - every other /api page (paycheck, expenses, debts, goals, advisor, ...) needs role CUSTOMER,
 *  - requests are rate limited before anything else happens,
 *  - no cookies or server sessions, so CSRF does not apply (the token travels in a header).
 */
@Configuration
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    /** Stops Spring from creating a hidden default user with a random password. Real sign-in goes through /api/auth/login only. */
    @Bean
    public UserDetailsService noDefaultUser() {
        return username -> {
            throw new UsernameNotFoundException("No such user");
        };
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public TokenService tokenService(@Value("${app.security.jwt-secret:}") String secret,
                                     @Value("${app.security.token-hours:8}") long hours) {
        byte[] key;
        if (secret == null || secret.isBlank()) {
            key = new byte[48];
            new SecureRandom().nextBytes(key);
            log.warn("JWT_SECRET is not set, so a random secret is used for this run. Everyone is signed out when the backend restarts. "
                    + "Set JWT_SECRET (32+ characters) in backend/.env to keep people signed in.");
        } else {
            key = secret.getBytes(StandardCharsets.UTF_8);
            if (key.length < 32) {
                throw new IllegalStateException("JWT_SECRET must be at least 32 characters. Make one with: openssl rand -base64 48");
            }
        }
        return new TokenService(key, Duration.ofHours(hours), Clock.systemUTC());
    }

    @Bean
    public LoginThrottle loginThrottle() {
        return new LoginThrottle(5, 10 * 60_000L, 10_000, System::currentTimeMillis);
    }

    /**
     * The key that encrypts 2FA secrets: TWOFA_ENCRYPTION_KEY if set (recommended), otherwise JWT_SECRET.
     * With neither, 2FA is "not ready" and the server refuses sign-in for anyone who must use it (it fails closed).
     */
    @Bean
    public TwoFactorVault twoFactorVault(@Value("${app.security.twofa-key:}") String twofaKey, @Value("${app.security.jwt-secret:}") String jwtSecret) {
        String material = twofaKey == null || twofaKey.isBlank() ? jwtSecret : twofaKey;
        if (material == null || material.isBlank()) {
            log.warn("No TWOFA_ENCRYPTION_KEY or JWT_SECRET is set, so two-factor sign-in is not available. Administrators cannot sign in until one is set.");
            return new TwoFactorVault(null);
        }
        if (material.length() < 32) {
            throw new IllegalStateException("TWOFA_ENCRYPTION_KEY must be at least 32 characters. Make one with: openssl rand -base64 48");
        }
        return new TwoFactorVault(new SecretBox(material));
    }

    @Bean
    public RequestMetrics requestMetrics() {
        return new RequestMetrics(System::currentTimeMillis);
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, TokenService tokens, AppUserRepository users, SecurityEventService events,
                                           @Qualifier("corsConfigurationSource") CorsConfigurationSource cors,
                                           @Value("${app.security.rate-limit.enabled:true}") boolean rateLimitEnabled,
                                           @Value("${app.security.rate-limit.api-per-minute:240}") int apiPerMinute,
                                           @Value("${app.security.rate-limit.auth-per-minute:20}") int authPerMinute) throws Exception {
        AccountLookup accounts = id -> users.findById(id).map(u -> new AccountLookup.Account(u.getRole(), u.isEnabled()));
        RateLimitFilter rateLimit = new RateLimitFilter(rateLimitEnabled,
                new RateLimiter(apiPerMinute, 60_000L, 20_000, System::currentTimeMillis),
                new RateLimiter(authPerMinute, 60_000L, 20_000, System::currentTimeMillis),
                new RateLimiter(1, 60_000L, 20_000, System::currentTimeMillis),
                events);
        http.csrf(csrf -> csrf.disable())
                .cors(c -> c.configurationSource(cors))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(h -> h
                        .contentSecurityPolicy(c -> c.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                        .frameOptions(f -> f.deny()))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/auth/register", "/api/auth/login", "/api/auth/2fa/verify", "/api/auth/2fa/setup/**",
                                "/api/health", "/api/lab/**", "/error").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/auth/**", "/api/profile/**").authenticated()
                        .anyRequest().hasRole("CUSTOMER"))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
                        .accessDeniedHandler(new ApiAccessDeniedHandler(events)))
                .addFilterBefore(rateLimit, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new TokenAuthFilter(tokens, accounts), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
