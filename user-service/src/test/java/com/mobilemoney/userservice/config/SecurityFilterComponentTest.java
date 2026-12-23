// SecurityFilterComponentTest.java
package com.mobilemoney.userservice.config;

import com.mobilemoney.userservice.client.AuthServiceClient;
import com.mobilemoney.userservice.dto.TokenValidationResponse;
import com.mobilemoney.userservice.entity.User;
import com.mobilemoney.userservice.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest
class SecurityFilterComponentTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuthServiceClient authServiceClient;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private JwtUtil jwtUtil;

    @Test
    void accessProtectedEndpoint_WithoutToken_ShouldReturnUnauthorized() throws Exception {
        // Act & Assert
        mockMvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void accessPublicEndpoint_WithoutToken_ShouldSucceed() throws Exception {
        // Act & Assert
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk());
    }

    @Test
    void accessProtectedEndpoint_WithValidToken_ShouldSucceed() throws Exception {
        // Arrange
        String validToken = "Bearer valid.jwt.token";

        TokenValidationResponse validationResponse = new TokenValidationResponse(
                true,
                1L,
                "client",
                "john",
                "john@email.com",
                true,
                "Token valide",
                LocalDateTime.now()
        );

        when(authServiceClient.validateToken(any()))
                .thenReturn(ResponseEntity.ok(validationResponse));

        when(jwtUtil.validateTokenLocally("valid.jwt.token"))
                .thenReturn(true);

        User mockUser = new User();
        mockUser.setIdUser(1L);
        mockUser.setUsername("john");
        when(userRepository.findById(1L))
                .thenReturn(Optional.of(mockUser));

        // Act & Assert
        mockMvc.perform(get("/api/v1/me")
                        .header("Authorization", validToken))
                .andExpect(status().isOk());
    }

    @Test
    void accessAdminEndpoint_WithNonAdminToken_ShouldReturnForbidden() throws Exception {
        // Arrange
        String clientToken = "Bearer client.jwt.token";

        TokenValidationResponse validationResponse = new TokenValidationResponse(
                true,
                2L,
                "client",  // Rôle client, pas admin
                "clientUser",
                "client@email.com",
                true,
                "Token valide",
                LocalDateTime.now()
        );

        when(authServiceClient.validateToken(any()))
                .thenReturn(ResponseEntity.ok(validationResponse));

        when(jwtUtil.validateTokenLocally("client.jwt.token"))
                .thenReturn(true);

        // Act & Assert - Tentative d'accès à un endpoint admin
        mockMvc.perform(get("/api/v1/users/1")
                        .header("Authorization", clientToken))
                .andExpect(status().isForbidden());
    }
}