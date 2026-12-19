package com.jobcard.management.service;

import com.jobcard.management.enums.Role;
import com.jobcard.management.exception.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Locale;

@Service
public class OtpService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final EmailService emailService;
    private final int otpExpirationSeconds;
    private final Map<Key, OtpData> otpStore = new HashMap<>();
    private final Map<Key, ResetData> resetStore = new HashMap<>();
    private record Key(String email, Role role) {}
    private record OtpData(String otp, long expires, long sentAt, int attempts) {}
    private record ResetData(String token, long expires) {}

    public OtpService(EmailService emailService, @Value("${app.otp.expiration-seconds}") int otpExpirationSeconds) {
        this.emailService = emailService;
        this.otpExpirationSeconds = otpExpirationSeconds;
    }

    public void generateAndSendOtp(String email, Role role) {
        Key key = new Key(email, role);
        String otp = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        OtpData data;
        synchronized (this) {
            long now = System.currentTimeMillis();
            otpStore.values().removeIf(v -> v.expires() <= now);
            resetStore.values().removeIf(v -> v.expires() <= now);
            OtpData existing = otpStore.get(key);
            if (existing != null && now - existing.sentAt() < 60_000) {
                throw new BadRequestException("Please wait 60 seconds before requesting another OTP");
            }
            if (otpStore.size() >= 10000 || resetStore.size() >= 10000) {
                throw new BadRequestException("Too many pending requests; try again later");
            }
            data = new OtpData(otp, now + otpExpirationSeconds * 1000L, now, 0);
            otpStore.put(key, data);
            resetStore.remove(key);
        }
        try {
            emailService.send(email, "OTP for Password Reset - Job Card Management",
                    "Your password reset OTP is: " + otp + ". It expires in " + otpExpirationSeconds / 60 + " minutes.");
        } catch (RuntimeException ex) {
            synchronized (this) { otpStore.remove(key, data); }
            throw ex;
        }
    }

    public synchronized String verifyOtp(String email, String otp, Role role) {
        Key key = new Key(email, role);
        OtpData data = otpStore.get(key);
        long now = System.currentTimeMillis();
        if (data == null || data.expires() <= now || data.attempts() >= 5) return null;
        if (!data.otp().equals(otp)) {
            otpStore.put(key, new OtpData(data.otp(), data.expires(), data.sentAt(), data.attempts() + 1));
            return null;
        }
        // Keep a spent entry until expiry to preserve the resend cooldown.
        otpStore.put(key, new OtpData(data.otp(), data.expires(), data.sentAt(), 5));
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        resetStore.put(key, new ResetData(token, now + 300_000));
        return token;
    }

    public synchronized boolean consumeResetToken(String email, Role role, String token) {
        Key key = new Key(email, role);
        ResetData data = resetStore.get(key);
        if (data == null || data.expires() <= System.currentTimeMillis() || !data.token().equals(token)) return false;
        resetStore.remove(key);
        return true;
    }
}
