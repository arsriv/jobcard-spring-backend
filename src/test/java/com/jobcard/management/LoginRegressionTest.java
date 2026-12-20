package com.jobcard.management;

import com.jobcard.management.dto.request.UserSignupRequest;
import com.jobcard.management.dto.request.ForgotPasswordRequest;
import com.jobcard.management.dto.request.ResetPasswordRequest;
import com.jobcard.management.enums.Role;
import com.jobcard.management.exception.BadRequestException;
import com.jobcard.management.service.EmailService;
import com.jobcard.management.service.OtpService;
import com.jobcard.management.service.PasswordResetService;
import org.mockito.ArgumentCaptor;
import static org.mockito.Mockito.*;
import com.jobcard.management.exception.UnauthorizedException;
import com.jobcard.management.model.User;
import com.jobcard.management.repository.UserRepository;
import com.jobcard.management.repository.ServiceRequestRepository;
import com.jobcard.management.security.JwtTokenProvider;
import com.jobcard.management.service.AuthService;
import com.mongodb.client.MongoClients;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.repository.support.MongoRepositoryFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class LoginRegressionTest {
    @Test
    @EnabledIfSystemProperty(named = "test.mongo.port", matches = "[0-9]+")
    void signupAndFreshLogin() {
        try (var client = MongoClients.create("mongodb://127.0.0.1:" + System.getProperty("test.mongo.port"))) {
            var database = "jobcard_test_" + UUID.randomUUID();
            try {
                var mongo = new MongoTemplate(client, database);
                var users = new MongoRepositoryFactory(mongo).getRepository(UserRepository.class);
                var encoder = new BCryptPasswordEncoder();
                var jwt = new JwtTokenProvider("test-only-secret-at-least-32-bytes-long", 60000, 120000);
                var auth = new AuthService(users, null, null, encoder, jwt,
                        new MongoRepositoryFactory(mongo).getRepository(ServiceRequestRepository.class));
                var signup = new UserSignupRequest();
                signup.setEmpId("42");
                signup.setName("Test");
                signup.setGroup("Test");
                signup.setEmail("Test@example.com");
                signup.setPassword(" Case Sensitive! ");
                assertTrue(jwt.validateToken(auth.registerUser(signup).getAccessToken()));
                var stored = mongo.findById("42", User.class);
                assertTrue(encoder.matches(signup.getPassword(), stored.getPassword()));
                assertEquals("42", auth.authenticateUser(signup.getEmail(), signup.getPassword()).getUserId());
                assertThrows(UnauthorizedException.class, () -> auth.authenticateUser(signup.getEmail(), "wrong"));
                assertEquals("42", auth.authenticateUser("test@example.com", signup.getPassword()).getUserId());
                signup.setEmail("test@example.com");
                signup.setEmpId("43");
                assertThrows(BadRequestException.class, () -> auth.registerUser(signup));

                var mail = mock(EmailService.class);
                var recovery = new PasswordResetService(users, null, null, new OtpService(mail, 300), encoder);
                var forgot = new ForgotPasswordRequest();
                forgot.setEmail("test@example.com");
                recovery.sendOtp(forgot, Role.USER);
                var body = ArgumentCaptor.forClass(String.class);
                verify(mail).send(eq("Test@example.com"), anyString(), body.capture());
                var code = body.getValue().replaceAll(".*OTP is: ([0-9]{6}).*", "$1");
                var reset = new ResetPasswordRequest();
                reset.setEmail("test@example.com");
                reset.setResetToken(recovery.verifyOtp("TEST@example.com", code, Role.USER));
                reset.setNewPassword("new password");
                reset.setConfirmPassword(reset.getNewPassword());
                recovery.resetPassword(reset, Role.USER);
                assertThrows(UnauthorizedException.class, () -> recovery.resetPassword(reset, Role.USER));
                assertThrows(UnauthorizedException.class, () -> auth.authenticateUser(reset.getEmail(), signup.getPassword()));
                assertEquals("42", auth.authenticateUser(reset.getEmail(), reset.getNewPassword()).getUserId());

                var legacyHash = new BCryptPasswordEncoder(BCryptPasswordEncoder.BCryptVersion.$2B).encode("legacy");
                mongo.getCollection("users").insertOne(new org.bson.Document("_id", "43")
                        .append("email", "test@example.com").append("password", legacyHash).append("name", "Legacy"));
                assertEquals("43", auth.authenticateUser("test@example.com", "legacy").getUserId());
                assertThrows(UnauthorizedException.class, () -> auth.authenticateUser("TEST@example.com", "legacy"));
                assertThrows(UnauthorizedException.class, () -> auth.authenticateUser("Test@example.com", "legacy"));
                mongo.getCollection("service_requests").insertOne(new org.bson.Document("empId", "orphan"));
                signup.setEmpId("orphan");
                signup.setEmail("another@example.com");
                assertThrows(BadRequestException.class, () -> auth.registerUser(signup));
            } finally {
                client.getDatabase(database).drop();
            }
        }
    }
}
