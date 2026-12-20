package com.jobcard.management;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobcard.management.service.EmailService;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfSystemProperty(named = "test.mongo.port", matches = "[0-9]+")
class RecoveryApiTest {
    private static final String DATABASE = "deskrelay_recovery_" + UUID.randomUUID();

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry properties) {
        properties.add("spring.data.mongodb.uri", () -> "mongodb://127.0.0.1:" + System.getProperty("test.mongo.port"));
        properties.add("spring.data.mongodb.database", () -> DATABASE);
        properties.add("app.jwt.secret", () -> "test-only-token-key-long-enough-for-local-testing");
    }

    @AfterAll
    static void cleanup(@Autowired MongoTemplate mongo) {
        assertEquals(DATABASE, mongo.getDb().getName());
        mongo.getDb().drop();
    }

    @Autowired MockMvc http;
    @Autowired ObjectMapper json;
    @MockBean EmailService mail;

    private String send(String route, Map<String, String> body, int code) throws Exception {
        return http.perform(post("/api/auth/" + route).contentType("application/json")
                .content(json.writeValueAsBytes(body))).andExpect(status().is(code))
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void recoveryUsesTheRegisteredAccountAndAllowsFreshLogin() throws Exception {
        String email = "Test@example.com";
        send("signup", Map.of("email", email, "password", "old-password", "name", "Test",
                "empId", "123", "group", "Support"), 200);
        send("forgot-password?role=USER", Map.of("email", "test@example.com"), 200);
        var text = ArgumentCaptor.forClass(String.class);
        verify(mail).send(eq(email), anyString(), text.capture());
        String otp = text.getValue().replaceAll(".*OTP is: ([0-9]{6}).*", "$1");
        String result = send("verify-otp?role=USER", Map.of("email", email, "otp", otp), 200);
        String token = json.readTree(result).path("data").path("resetToken").asText();
        assertFalse(token.isBlank());
        var reset = Map.of("email", email, "resetToken", token, "newPassword", "new-password",
                "confirmPassword", "new-password");
        send("reset-password?role=USER", reset, 200);
        send("reset-password?role=USER", reset, 401);
        send("login", Map.of("email", email, "password", "old-password"), 401);
        String login = send("login", Map.of("email", email, "password", "new-password"), 200);
        String access = json.readTree(login).path("data").path("accessToken").asText();
        http.perform(get("/api/user/jobs").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk());
        http.perform(get("/api/admin/users").header("Authorization", "Bearer " + access))
                .andExpect(status().isForbidden());
    }
}
