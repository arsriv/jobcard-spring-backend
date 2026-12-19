package com.jobcard.management;

import com.jobcard.management.enums.Role;
import com.jobcard.management.security.JwtTokenProvider;
import com.jobcard.management.security.UserPrincipal;
import com.jobcard.management.service.EmailService;
import com.jobcard.management.service.OtpService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SecurityRegressionTest {
    @Test
    void tokensCannotBeInterchanged() {
        JwtTokenProvider provider = new JwtTokenProvider("test-only-secret-at-least-32-bytes-long", 60000, 120000);
        UserPrincipal user = UserPrincipal.builder().id("42").name("Test").email("test@example.com").role(Role.USER).build();
        String access = provider.generateAccessToken(user);
        String refresh = provider.generateRefreshToken(user);
        assertTrue(provider.validateToken(access));
        assertFalse(provider.validateToken(refresh));
        assertTrue(provider.validateRefreshToken(refresh));
        assertFalse(provider.validateRefreshToken(access));
        assertEquals("42", provider.getUserIdFromRefreshToken(refresh));
    }

    @Test
    void otpAndResetTokenAreBoundToAccountAndSingleUse() {
        EmailService email = mock(EmailService.class);
        OtpService otp = new OtpService(email, 300);
        String address = "test@example.com";
        otp.generateAndSendOtp(address, Role.USER);
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(email).send(eq(address), anyString(), body.capture());
        String code = body.getValue().replaceAll(".*OTP is: ([0-9]{6}).*", "$1");
        assertNull(otp.verifyOtp(address, code, Role.ADMIN));
        String token = otp.verifyOtp(address, code, Role.USER);
        assertNotNull(token);
        assertNull(otp.verifyOtp(address, code, Role.USER));
        assertFalse(otp.consumeResetToken(address, Role.ADMIN, token));
        assertTrue(otp.consumeResetToken(address, Role.USER, token));
        assertFalse(otp.consumeResetToken(address, Role.USER, token));
    }
}
