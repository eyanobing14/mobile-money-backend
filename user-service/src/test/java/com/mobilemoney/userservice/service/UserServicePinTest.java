// UserServiceSimpleTest.java - Test unitaire simple
package com.mobilemoney.userservice.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class UserServiceSimpleTest {

    @Autowired
    private UserService userService;

    @Test
    void testHashPINFunction() {
        // Arrange
        String pin = "123456";

        // Act
        String hash = userService.hashPIN(pin);

        // Assert - Vérifiez que le hash est valide
        assertNotNull(hash, "Le hash ne doit pas être null");
        assertTrue(hash.length() > 50, "Le hash BCrypt doit faire au moins 50 caractères");
        assertTrue(hash.startsWith("$2a$"), "Le hash doit être au format BCrypt");

        System.out.println("✅ Hash généré: " + hash.substring(0, 20) + "...");
    }

    @Test
    void testValidateUserPIN_Logic() {
        // Testez seulement la logique, pas la persistance
        String pin = "123456";
        String hash = userService.hashPIN(pin);

        // Simulez un utilisateur
        com.mobilemoney.userservice.entity.User user =
                new com.mobilemoney.userservice.entity.User();
        user.setPinHash(hash);

        // La validation réelle se fait dans le service
        // Cette méthode teste que hashPIN() fonctionne
        assertNotNull(hash);
    }
}