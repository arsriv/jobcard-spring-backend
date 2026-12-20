package com.jobcard.management;

import com.jobcard.management.controller.AuthController;
import com.jobcard.management.dto.request.AdminSignupRequest;
import com.jobcard.management.dto.request.OfficerCreateRequest;
import com.jobcard.management.enums.Role;
import com.jobcard.management.security.UserPrincipal;
import com.jobcard.management.service.AdminAuthService;
import com.jobcard.management.service.OfficerAuthService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class StaffSignupTest {
    @Test
    void requiresMatchingKeyOrAdmin() {
        var admins = mock(AdminAuthService.class);
        var officers = mock(OfficerAuthService.class);
        var controller = new AuthController(null, officers, admins, null, null);
        ReflectionTestUtils.setField(controller, "adminSignupKey", "a");
        ReflectionTestUtils.setField(controller, "officerSignupKey", "o");
        var admin = new AdminSignupRequest();
        var officer = new OfficerCreateRequest();
        assertThrows(AccessDeniedException.class, () -> controller.adminSignup(admin, "o", null));
        assertThrows(AccessDeniedException.class, () -> controller.officerSignup(officer, null, null));
        verifyNoInteractions(admins, officers);
        controller.adminSignup(admin, "a", null);
        controller.officerSignup(officer, "o", null);
        var principal = UserPrincipal.builder().role(Role.ADMIN).build();
        controller.adminSignup(admin, null, principal);
        controller.officerSignup(officer, null, principal);
        verify(admins, times(2)).registerAdmin(admin);
        verify(officers, times(2)).registerOfficer(officer);
    }
}
