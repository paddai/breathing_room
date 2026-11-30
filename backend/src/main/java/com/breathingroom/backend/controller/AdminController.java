package com.breathingroom.backend.controller;

import com.breathingroom.backend.dto.Dtos;
import com.breathingroom.backend.dto.SecurityDtos;
import com.breathingroom.backend.security.ClientIp;
import com.breathingroom.backend.security.CurrentUser;
import com.breathingroom.backend.service.AdminService;
import com.breathingroom.backend.service.LabService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Administrator pages. SecurityConfig lets only role ADMIN reach /api/admin/**; nobody else gets past the filter chain. */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService admin;
    private final LabService lab;

    public AdminController(AdminService admin, LabService lab) {
        this.admin = admin;
        this.lab = lab;
    }

    @GetMapping("/overview")
    public SecurityDtos.AdminOverview overview() {
        return admin.overview();
    }

    @GetMapping("/users")
    public List<SecurityDtos.AdminUserRow> users() {
        return admin.listUsers();
    }

    @PostMapping("/users/{id}/disable")
    public ResponseEntity<Void> disable(@PathVariable Long id, HttpServletRequest request) {
        admin.setEnabled(CurrentUser.id(), id, false, ClientIp.of(request));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/users/{id}/enable")
    public ResponseEntity<Void> enable(@PathVariable Long id, HttpServletRequest request) {
        admin.setEnabled(CurrentUser.id(), id, true, ClientIp.of(request));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/users/{id}/reset-2fa")
    public ResponseEntity<Void> reset2fa(@PathVariable Long id, HttpServletRequest request) {
        admin.resetTwoFactor(CurrentUser.id(), id, ClientIp.of(request));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/login-activity")
    public List<SecurityDtos.EventRow> loginActivity(@RequestParam(defaultValue = "100") int limit) {
        return admin.loginActivity(limit);
    }

    @GetMapping("/security-events")
    public List<SecurityDtos.EventRow> securityEvents(@RequestParam(required = false) String type, @RequestParam(defaultValue = "100") int limit) {
        return admin.securityEvents(type, limit);
    }

    @GetMapping("/system")
    public SecurityDtos.SystemStatus system() {
        return admin.system();
    }

    @PostMapping("/system/test-ai")
    public Dtos.AiTestResult testAi() {
        return admin.testAi();
    }

    @GetMapping("/lab")
    public SecurityDtos.LabStatus lab(HttpServletRequest request) {
        return admin.lab(lab.isLocal(request));
    }

    @PostMapping("/lab/mode")
    public SecurityDtos.LabStatus labMode(@RequestBody SecurityDtos.LabModeRequest body, HttpServletRequest request) {
        return admin.switchLabMode(CurrentUser.id(), body.mode(), lab.isLocal(request), ClientIp.of(request));
    }

    @PostMapping("/lab/reset")
    public SecurityDtos.LabStatus labReset(HttpServletRequest request) {
        return admin.resetLab(lab.isLocal(request));
    }
}
