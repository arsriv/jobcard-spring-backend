package com.jobcard.management.controller;

import com.jobcard.management.dto.request.*;
import com.jobcard.management.dto.response.ApiResponse;
import com.jobcard.management.dto.response.JwtAuthResponse;
import com.jobcard.management.enums.Role;
import com.jobcard.management.exception.BadRequestException;
import com.jobcard.management.service.*;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.jobcard.management.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final DemoService demo;
    private final OfficerAuthService officerAuthService;
    private final AdminAuthService adminAuthService;
    private final PasswordResetService passwordResetService;
    @Value("${app.admin.signup-key}")
    private String adminSignupKey;
    @Value("${OFFICER_SIGNUP_KEY:}")
    private String officerSignupKey;

    private void authorizeSignup(UserPrincipal principal, String expected, String supplied, String role) {
        if (principal != null && principal.getRole() == Role.ADMIN) return;
        if (expected.isBlank()) {
            throw new AccessDeniedException("Ask an administrator to create your " + role + " account.");
        }
        if (supplied == null || !MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                supplied.getBytes(StandardCharsets.UTF_8))) {
            throw new AccessDeniedException("A valid " + role + " signup key is required.");
        }
    }

    public AuthController(AuthService authService,
                        OfficerAuthService officerAuthService,
                        AdminAuthService adminAuthService,
                        PasswordResetService passwordResetService, DemoService demo) {
        this.demo = demo;
        this.authService = authService;
        this.officerAuthService = officerAuthService;
        this.adminAuthService = adminAuthService;
        this.passwordResetService = passwordResetService;
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<JwtAuthResponse>> login(@Valid @RequestBody LoginRequest request, jakarta.servlet.http.HttpServletRequest http) {
        if (DemoService.isDemo(request.getEmail())) {
            return ResponseEntity.ok(ApiResponse.success("Demo started", demo.start(request.getPassword(), http.getRemoteAddr())));
        }
        JwtAuthResponse response = authService.authenticateUser(request.getEmail(), request.getPassword());
        return ResponseEntity.ok(ApiResponse.success("Login successful", response));
    }

    @PostMapping("/signup")
    public ResponseEntity<ApiResponse<JwtAuthResponse>> signup(@Valid @RequestBody UserSignupRequest request) {
        DemoService.requireRegular(request.getEmail());
        JwtAuthResponse response = authService.registerUser(request);
        return ResponseEntity.ok(ApiResponse.success("Registration successful", response));
    }

    @PostMapping("/admin/login")
    public ResponseEntity<ApiResponse<JwtAuthResponse>> adminLogin(@Valid @RequestBody LoginRequest request) {
        JwtAuthResponse response = adminAuthService.authenticateAdmin(request.getEmail(), request.getPassword());
        return ResponseEntity.ok(ApiResponse.success("Admin login successful", response));
    }

    @PostMapping("/admin/signup")
    public ResponseEntity<ApiResponse<JwtAuthResponse>> adminSignup(@Valid @RequestBody AdminSignupRequest request,
            @RequestHeader(value = "X-Admin-Signup-Key", required = false) String signupKey,
            @AuthenticationPrincipal UserPrincipal principal) {
        authorizeSignup(principal, adminSignupKey, signupKey, "admin");
        DemoService.requireRegular(request.getEmail());
        JwtAuthResponse response = adminAuthService.registerAdmin(request);
        return ResponseEntity.ok(ApiResponse.success("Admin registration successful", response));
    }

    @PostMapping("/officer/login")
    public ResponseEntity<ApiResponse<JwtAuthResponse>> officerLogin(@Valid @RequestBody LoginRequest request) {
        JwtAuthResponse response = officerAuthService.authenticateOfficer(request.getEmail(), request.getPassword());
        return ResponseEntity.ok(ApiResponse.success("Officer login successful", response));
    }

    @PostMapping("/officer/signup")
    public ResponseEntity<ApiResponse<JwtAuthResponse>> officerSignup(@Valid @RequestBody OfficerCreateRequest request,
            @RequestHeader(value = "X-Officer-Signup-Key", required = false) String signupKey,
            @AuthenticationPrincipal UserPrincipal principal) {
        authorizeSignup(principal, officerSignupKey, signupKey, "officer");
        DemoService.requireRegular(request.getEmailId());
        JwtAuthResponse response = officerAuthService.registerOfficer(request);
        return ResponseEntity.ok(ApiResponse.success("Officer registration successful", response));
    }

    @PostMapping("/refresh-token")
    public ResponseEntity<ApiResponse<JwtAuthResponse>> refreshToken(@Valid @RequestBody RefreshTokenRequest request) {
        JwtAuthResponse response = authService.refreshAccessToken(request.getRefreshToken());
        return ResponseEntity.ok(ApiResponse.success("Token refreshed", response));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request,
            @RequestParam(defaultValue = "USER") Role role) {
        passwordResetService.sendOtp(request, role);
        return ResponseEntity.ok(ApiResponse.success("OTP sent to email"));
    }

    @PostMapping("/verify-otp")
    public ResponseEntity<ApiResponse<Map<String, String>>> verifyOtp(
            @Valid @RequestBody OtpVerificationRequest request,
            @RequestParam(defaultValue = "USER") Role role) {
        String resetToken = passwordResetService.verifyOtp(request.getEmail(), request.getOtp(), role);
        if (resetToken == null) {
            throw new BadRequestException("Invalid or expired OTP");
        }
        return ResponseEntity.ok(ApiResponse.success("OTP verified", Map.of("resetToken", resetToken)));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request,
            @RequestParam(defaultValue = "USER") Role role) {
        passwordResetService.resetPassword(request, role);
        return ResponseEntity.ok(ApiResponse.success("Password reset successful"));
    }
}
