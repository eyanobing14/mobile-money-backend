// src/test/java/com/mobilemoney/userservice/SimpleTest.java
package com.mobilemoney.userservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class SimpleTest {
    @Test
    void contextLoads() {
        assertTrue(true, "Les tests fonctionnent !");
    }
}