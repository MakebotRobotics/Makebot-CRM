
package com.makebot.crm.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.when;

import com.makebot.crm.auth.AuthService;
import com.makebot.crm.user.UserRepository;
import com.makebot.crm.user.User;
import com.makebot.crm.user.Role;
import com.makebot.crm.user.UserController;
import com.makebot.crm.auth.AuthController;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.util.Optional;

@WebMvcTest(controllers = {UserController.class, AuthController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class SecurityConfigTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AuthService authService;
    
    @MockitoBean
    UserRepository userRepository;

    @MockitoBean
    JwtService jwtService;

    @Test
    void anonymousApiIsRejected() throws Exception {
        mvc.perform(get("/api/v1/users"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void viewerCannotUseAdminUserManagement() throws Exception {
        User viewer = new User("viewer@example.com", "unused", "Viewer", Role.VIEWER);
        when(jwtService.valid("test-token")).thenReturn(true);
        when(jwtService.subject("test-token")).thenReturn("viewer@example.com");
        when(userRepository.findByEmailIgnoreCase("viewer@example.com")).thenReturn(Optional.of(viewer));

        mvc.perform(get("/api/v1/users")
                .header("Authorization", "Bearer test-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidTokenIsRejected() throws Exception {
        when(jwtService.valid("garbage")).thenReturn(false);

        mvc.perform(get("/api/v1/users")
                .header("Authorization", "Bearer garbage"))
                .andExpect(status().isUnauthorized());
    }
}
