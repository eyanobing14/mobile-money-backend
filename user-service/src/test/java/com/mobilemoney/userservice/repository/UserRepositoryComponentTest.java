// UserRepositoryComponentTest.java
package com.mobilemoney.userservice.repository;

import com.mobilemoney.userservice.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
class UserRepositoryComponentTest {

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private UserRepository userRepository;

    @Test
    void findByPhone_UserExists_ShouldReturnUser() {
        // Arrange
        User user = new User();
        user.setPhone("+221771111111");
        user.setUsername("user1");
        user.setEmail("user1@email.com");
        user.setRole("client");
        user.setPinHash("hashed123");
        user.setIsActive(true);

        entityManager.persist(user);
        entityManager.flush();

        // Act
        Optional<User> found = userRepository.findByPhone("+221771111111");

        // Assert
        assertTrue(found.isPresent());
        assertEquals("user1", found.get().getUsername());
        assertEquals("client", found.get().getRole());
    }

    @Test
    void findByPhone_UserNotExists_ShouldReturnEmpty() {
        // Act
        Optional<User> found = userRepository.findByPhone("+221779999999");

        // Assert
        assertFalse(found.isPresent());
    }

    @Test
    void existsByPhoneAndIdUserNot_PhoneExistsForDifferentUser_ShouldReturnTrue() {
        // Arrange
        User user1 = new User();
        user1.setPhone("+221772222222");
        user1.setUsername("user2");
        user1.setEmail("user2@email.com");
        user1.setRole("client");
        user1.setPinHash("hashed1");
        user1.setIsActive(true);
        entityManager.persist(user1);

        User user2 = new User();
        user2.setPhone("+221773333333");
        user2.setUsername("user3");
        user2.setEmail("user3@email.com");
        user2.setRole("agent");
        user2.setPinHash("hashed2");
        user2.setIsActive(true);
        entityManager.persist(user2);

        entityManager.flush();

        // Act
        boolean exists = userRepository.existsByPhoneAndIdUserNot("+221772222222", 999L);

        // Assert
        assertTrue(exists, "Le phone doit exister pour un autre utilisateur");
    }

    @Test
    void saveUser_ShouldPersistCorrectly() {
        // Arrange
        User newUser = new User();
        newUser.setPhone("+221774444444");
        newUser.setUsername("newuser");
        newUser.setEmail("new@email.com");
        newUser.setRole("marchand");
        newUser.setPinHash("$2a$10$hashed");
        newUser.setIsActive(true);

        // Act
        User savedUser = userRepository.save(newUser);
        entityManager.flush();
        entityManager.clear();

        // Assert
        User found = entityManager.find(User.class, savedUser.getIdUser());
        assertNotNull(found);
        assertEquals("newuser", found.getUsername());
        assertEquals("+221774444444", found.getPhone());
        assertTrue(found.getIsActive());
    }
}