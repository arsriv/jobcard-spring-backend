package com.jobcard.management.service;

import com.jobcard.management.repository.ServiceRequestRepository;
import com.jobcard.management.exception.BadRequestException;
import com.jobcard.management.dto.request.UserSignupRequest;
import com.jobcard.management.dto.response.JwtAuthResponse;
import com.jobcard.management.enums.Role;
import com.jobcard.management.exception.UnauthorizedException;
import com.jobcard.management.model.User;
import com.jobcard.management.repository.UserRepository;
import com.jobcard.management.repository.AdminRepository;
import com.jobcard.management.repository.OfficerRepository;
import com.jobcard.management.security.JwtTokenProvider;
import com.jobcard.management.security.UserPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final ServiceRequestRepository jobs;
    private final AdminRepository adminRepository;
    private final OfficerRepository officerRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;

    public AuthService(UserRepository userRepository, AdminRepository adminRepository, OfficerRepository officerRepository,
                      PasswordEncoder passwordEncoder,
                      JwtTokenProvider jwtTokenProvider, ServiceRequestRepository jobs) {
        this.jobs = jobs;
        this.userRepository = userRepository;
        this.adminRepository = adminRepository;
        this.officerRepository = officerRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    public JwtAuthResponse authenticateUser(String email, String password) {
        User user = userRepository.resolveEmail(email)
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));

        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new UnauthorizedException("Invalid email or password");
        }

        UserPrincipal principal = UserPrincipal.builder()
                .id(user.getId())
                .email(user.getEmail())
                .name(user.getName())
                .role(Role.USER)
                .build();

        return generateAuthResponse(principal);
    }

    public JwtAuthResponse registerUser(UserSignupRequest request) {
        // A deleted account's job history still belongs to its original owner.
        if (jobs.existsByEmpId(request.getEmpId())) {
            throw new BadRequestException("Employee ID is already in use");
        }
        if (userRepository.existsByEmailIgnoreCase(request.getEmail())) {
            throw new BadRequestException("Email already registered");
        }

        User user = User.builder()
                .id(request.getEmpId())
                .name(request.getName())
                .email(request.getEmail())
                .group(request.getGroup())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(Role.USER)
                .build();

        user = userRepository.insert(user);

        UserPrincipal principal = UserPrincipal.builder()
                .id(user.getId())
                .email(user.getEmail())
                .name(user.getName())
                .role(Role.USER)
                .build();

        return generateAuthResponse(principal);
    }

    public JwtAuthResponse refreshAccessToken(String refreshToken) {
        if (!jwtTokenProvider.validateRefreshToken(refreshToken)) {
            throw new UnauthorizedException("Invalid refresh token");
        }

        String id = jwtTokenProvider.getUserIdFromRefreshToken(refreshToken);
        Role role = jwtTokenProvider.getRoleFromRefreshToken(refreshToken);
        UserPrincipal principal = (switch (role) {
            case USER -> userRepository.findById(id).map(u -> UserPrincipal.builder().id(u.getId())
                    .email(u.getEmail()).name(u.getName()).role(role).build());
            case ADMIN -> adminRepository.findById(id).map(u -> UserPrincipal.builder().id(u.getId())
                    .email(u.getEmail()).name(u.getName()).role(role).build());
            case OFFICER -> officerRepository.findById(id).map(u -> UserPrincipal.builder().id(u.getId())
                    .email(u.getEmailId()).name(u.getName()).role(role).build());
        }).orElseThrow(() -> new UnauthorizedException("Account no longer exists"));
        return generateAuthResponse(principal);
    }

    private JwtAuthResponse generateAuthResponse(UserPrincipal principal) {
        String accessToken = jwtTokenProvider.generateAccessToken(principal);
        String refreshToken = jwtTokenProvider.generateRefreshToken(principal);

        return JwtAuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .userId(principal.getId())
                .name(principal.getName())
                .email(principal.getEmail())
                .role(principal.getRole())
                .build();
    }
}
