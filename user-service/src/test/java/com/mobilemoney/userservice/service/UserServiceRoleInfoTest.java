// UserServiceRoleInfoTest.java - Critique pour vos services externes
package com.mobilemoney.userservice.service;

import com.mobilemoney.userservice.entity.Client;
import com.mobilemoney.userservice.entity.User;
import com.mobilemoney.userservice.repository.ClientRepository;
import com.mobilemoney.userservice.repository.UserRepository;
import com.mobilemoney.userservice.dto.RoleInfoResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class UserServiceRoleInfoTest {

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ClientRepository clientRepository;

    @Test
    void getRoleInfoByCode_ClientExists_ShouldReturnInfo() {
        // Arrange
        User user = new User();
        user.setPhone("+221771111111");
        user.setUsername("client1");
        user.setRole("client");
        user.setPinHash("hashed");
        user.setIsActive(true);
        User savedUser = userRepository.save(user);

        Client client = new Client();
        client.setIdClient(savedUser.getIdUser());
        client.setCodeClient("CL001");
        clientRepository.save(client);

        // Act
        RoleInfoResponse response = userService.getRoleInfoByCode(
                "CL001", "client", savedUser.getIdUser()
        );

        // Assert
        assertNotNull(response);
        assertEquals(savedUser.getIdUser(), response.idUser());
        assertEquals("client", response.role());
        assertTrue(response.isActive());
    }

    @Test
    void getRoleInfoByCode_InvalidCode_ShouldThrowException() {
        // Arrange
        User user = new User();
        user.setPhone("+221772222222");
        user.setUsername("user3");
        user.setRole("client");
        user.setPinHash("hashed");
        user.setIsActive(true);
        User savedUser = userRepository.save(user);

        // Act & Assert
        UserService.RoleInfoNotFoundException exception = assertThrows(
                UserService.RoleInfoNotFoundException.class,
                () -> userService.getRoleInfoByCode(
                        "INVALID_CODE", "client", savedUser.getIdUser()
                )
        );

        assertTrue(exception.getMessage().contains("Client non trouvé"));
    }
}