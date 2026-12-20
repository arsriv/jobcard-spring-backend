package com.jobcard.management;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobcard.management.dto.request.JobSubmitRequest;
import com.jobcard.management.exception.BadRequestException;
import com.jobcard.management.exception.UnauthorizedException;
import com.jobcard.management.security.JwtTokenProvider;
import com.jobcard.management.service.DemoService;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class DemoServiceTest {
    private final JwtTokenProvider tokens = new JwtTokenProvider("local-test-only-long-secret-for-unit-test", 60000, 120000);
    private final DemoService demo = new DemoService(tokens, new ObjectMapper(), true);

    @Test
    void signedDemoHasNoProductionAuthoritiesOrRefreshAndCannotShareJobs() {
        var a = demo.start("Explore-DeskRelay", "test");
        var b = demo.start("Explore-DeskRelay", "test");
        var principal = tokens.getUserPrincipalFromToken(a.getAccessToken());
        assertEquals("[ROLE_DEMO]", principal.getAuthorities().toString());
        assertNull(a.getRefreshToken());
        assertFalse(tokens.validateRefreshToken(a.getAccessToken()));
        var job = new JobSubmitRequest();
        job.setEmail("untrusted@example.com");
        job.setServices(List.of("VPN Setup"));
        assertEquals(DemoService.EMAIL, demo.submit(a.getUserId(), job).getEmail());
        assertEquals(6, demo.list(a.getUserId()).size());
        assertEquals(5, demo.list(b.getUserId()).size());
        demo.end(a.getUserId());
        assertThrows(UnauthorizedException.class, () -> demo.list(a.getUserId()));
        assertThrows(BadRequestException.class, () -> DemoService.requireRegular(DemoService.EMAIL.toUpperCase()));
    }

    @Test
    void limitsRequestsAndLoginAttempts() {
        assertThrows(UnauthorizedException.class, () -> demo.start("wrong", "test"));
        var a = demo.start("Explore-DeskRelay", "test");
        for (int i = 0; i < 10; i++) demo.submit(a.getUserId(), new JobSubmitRequest());
        assertThrows(ResponseStatusException.class, () -> demo.submit(a.getUserId(), new JobSubmitRequest()));
        for (int i = 0; i < 13; i++) demo.start("Explore-DeskRelay", "test");
        assertThrows(ResponseStatusException.class, () -> demo.start("Explore-DeskRelay", "test"));
        assertThrows(ResponseStatusException.class, () ->
                new DemoService(tokens, new ObjectMapper(), false).start("Explore-DeskRelay", "test"));
    }
}
