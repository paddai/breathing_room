package com.breathingroom.backend.controller;

import com.breathingroom.backend.dto.Dtos;
import com.breathingroom.backend.dto.SecurityDtos;
import com.breathingroom.backend.logic.TokenService;
import com.breathingroom.backend.security.ClientIp;
import com.breathingroom.backend.security.CurrentUser;
import com.breathingroom.backend.service.AuthService;
import com.breathingroom.backend.service.TwoFactorService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;
    private final TwoFactorService twoFactor;
    private final TokenService tokens;

    public AuthController(AuthService auth, TwoFactorService twoFactor, TokenService tokens) {
        this.auth = auth;
        this.twoFactor = twoFactor;
        this.tokens = tokens;
    }

    @PostMapping("/register")
    public Dtos.AuthResponse register(@RequestBody Dtos.AuthRequest body, HttpServletRequest request) {
        return auth.register(body, ClientIp.of(request));
    }

    /** Step one. The answer is either a finished sign-in, or "enter your 2FA code" / "set up 2FA" with a short-lived challengeToken. */
    @PostMapping("/login")
    public Dtos.AuthResponse login(@RequestBody Dtos.AuthRequest body, HttpServletRequest request) {
        return auth.login(body, ClientIp.of(request));
    }

    @GetMapping("/me")
    public Dtos.UserDto me() {
        return auth.me(CurrentUser.id());
    }

    @PostMapping("/delete-account")
    public ResponseEntity<Void> deleteAccount(@RequestBody Dtos.PasswordRequest body, HttpServletRequest request) {
        auth.deleteAccount(CurrentUser.id(), body.password(), ClientIp.of(request));
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------------------ two-factor

    /** Step two of sign-in: the code from the authenticator app (or a recovery code). */
    @PostMapping("/2fa/verify")
    public Dtos.AuthResponse verify(@RequestBody SecurityDtos.CodeRequest body, HttpServletRequest request) {
        return twoFactor.verifyLogin(body.challengeToken(), body.code(), ClientIp.of(request));
    }

    @GetMapping("/2fa/status")
    public SecurityDtos.TwoFactorStatus status() {
        return twoFactor.status(CurrentUser.id());
    }

    /** Setup works two ways: with a challengeToken (administrators, during sign-in) or when already signed in (customers, from Settings). */
    @PostMapping("/2fa/setup/start")
    public SecurityDtos.SetupStartResponse setupStart(@RequestBody(required = false) SecurityDtos.SetupStartRequest body) {
        return twoFactor.startSetup(setupUserId(body == null ? null : body.challengeToken()));
    }

    @PostMapping("/2fa/setup/confirm")
    public SecurityDtos.SetupConfirmResponse setupConfirm(@RequestBody SecurityDtos.SetupConfirmRequest body, HttpServletRequest request) {
        boolean viaChallenge = body.challengeToken() != null && !body.challengeToken().isBlank();
        return twoFactor.confirmSetup(setupUserId(body.challengeToken()), body.code(), viaChallenge, ClientIp.of(request));
    }

    @PostMapping("/2fa/disable")
    public ResponseEntity<Void> disable(@RequestBody SecurityDtos.DisableRequest body, HttpServletRequest request) {
        twoFactor.disable(CurrentUser.id(), body.password(), body.code(), ClientIp.of(request));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/2fa/recovery-codes")
    public SecurityDtos.RecoveryCodesResponse newRecoveryCodes(@RequestBody SecurityDtos.RegenerateRequest body, HttpServletRequest request) {
        return twoFactor.regenerateRecoveryCodes(CurrentUser.id(), body.code(), ClientIp.of(request));
    }

    private Long setupUserId(String challengeToken) {
        if (challengeToken != null && !challengeToken.isBlank()) {
            return tokens.verifyTyped(challengeToken, TokenService.MFA_SETUP)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Your sign-in step expired. Please enter your email and password again."));
        }
        return CurrentUser.id();
    }
}
