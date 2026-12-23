// UserServiceUnitTest.java
package com.mobilemoney.userservice.service;

import com.mobilemoney.userservice.dto.UpdateProfileRequest;
import com.mobilemoney.userservice.dto.UserProfileResponse;
import com.mobilemoney.userservice.entity.User;
import com.mobilemoney.userservice.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceUnitTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private ClientRepository clientRepository;

    @Mock
    private AgentRepository agentRepository;

    @Mock
    private MarchandRepository marchandRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UserService userService;

    private User testUser;

    @BeforeEach
    void setUp() {
        testUser = new User();
        testUser.setIdUser(1L);
        testUser.setPhone("+221771234567");
        testUser.setUsername("john");
        testUser.setEmail("john@email.com");
        testUser.setRole("client");
        testUser.setPinHash("$2a$10$hashed");
        testUser.setIsActive(true);
        testUser.setCreatedAt(LocalDateTime.now());
        testUser.setUpdatedAt(LocalDateTime.now());
    }

    @Test
    void getMyProfile_UserExists_ShouldReturnProfile() {
        // Arrange
        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));

        // Act
        UserProfileResponse response = userService.getMyProfile(1L);

        // Assert
        assertNotNull(response);
        assertEquals(1L, response.idUser());
        assertEquals("john", response.username());
        assertEquals("client", response.role());
        assertTrue(response.isActive());

        // Vérification comportement
        verify(userRepository, times(1)).findById(1L);
        verifyNoMoreInteractions(userRepository);
    }

    @Test
    void getMyProfile_UserNotFound_ShouldThrowException() {
        // Arrange
        when(userRepository.findById(999L)).thenReturn(Optional.empty());

        // Act & Assert
        UserService.UserNotFoundException exception = assertThrows(
                UserService.UserNotFoundException.class,
                () -> userService.getMyProfile(999L)
        );

        assertTrue(exception.getMessage().contains("Utilisateur non trouvé"));
        verify(userRepository, times(1)).findById(999L);
    }

    @Test
    void validateUserPIN_CorrectPIN_ShouldReturnTrue() {
        // Arrange
        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(passwordEncoder.matches("123456", "$2a$10$hashed")).thenReturn(true);

        // Act
        boolean isValid = userService.validateUserPIN(1L, "123456");

        // Assert
        assertTrue(isValid);
        verify(passwordEncoder, times(1)).matches("123456", "$2a$10$hashed");
    }

    @Test
    void updateMyProfile_PhoneAlreadyExists_ShouldThrowConflict() {
        // Arrange
        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(userRepository.existsByPhoneAndIdUserNot("+221778888888", 1L))
                .thenReturn(true);

        UpdateProfileRequest request = new UpdateProfileRequest(
                "+221778888888", // Phone déjà utilisé
                null, null, null, null, null, null, null
        );

        // Act & Assert
        UserService.ConflictException exception = assertThrows(
                UserService.ConflictException.class,
                () -> userService.updateMyProfile(1L, request)
        );

        assertTrue(exception.getMessage().contains("numéro de téléphone"));
        verify(userRepository).existsByPhoneAndIdUserNot("+221778888888", 1L);
    }

    @Test
    void hashPIN_ShouldReturnBCryptHash() {
        // Arrange
        when(passwordEncoder.encode("123456"))
                .thenReturn("$2a$10$fakeHashedPIN123456789012");

        // Act
        String hash = userService.hashPIN("123456");

        // Assert
        assertNotNull(hash);
        assertTrue(hash.startsWith("$2a$"));
        verify(passwordEncoder, times(1)).encode("123456");
    }
}