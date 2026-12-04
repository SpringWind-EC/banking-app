package com.revature.banking.service;

import com.revature.banking.exception.ValidationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class InputValidatorTest {

    @Test
    @DisplayName("Amounts typed by the user are turned into money")
    void testParseAmount() {
        assertEquals(new BigDecimal("25"), InputValidator.parseAmount("25"));
        assertEquals(new BigDecimal("25.50"), InputValidator.parseAmount("$25.50"));
    }

    @Test
    @DisplayName("Bad amounts are rejected")
    void testBadAmounts() {
        assertThrows(ValidationException.class, () -> InputValidator.parseAmount(""));
        assertThrows(ValidationException.class, () -> InputValidator.parseAmount("abc"));
        assertThrows(ValidationException.class, () -> InputValidator.parseAmount("0"));
        assertThrows(ValidationException.class, () -> InputValidator.parseAmount("-5"));
        assertThrows(ValidationException.class, () -> InputValidator.parseAmount("1.234"));
    }

    @Test
    @DisplayName("Usernames must be 3-50 letters, numbers or _")
    void testUsername() {
        assertEquals("alice_1", InputValidator.username(" alice_1 "));
        assertThrows(ValidationException.class, () -> InputValidator.username("al"));
        assertThrows(ValidationException.class, () -> InputValidator.username("has space"));
    }

    @Test
    @DisplayName("Passwords need 8+ characters with a letter and a number")
    void testPassword() {
        InputValidator.password("abcdefg1");
        assertThrows(ValidationException.class, () -> InputValidator.password("abc1"));
        assertThrows(ValidationException.class, () -> InputValidator.password("abcdefgh"));
        assertThrows(ValidationException.class, () -> InputValidator.password("12345678"));
    }

    @Test
    @DisplayName("Emails need an @ and a dot after it")
    void testEmail() {
        assertEquals("a@example.com", InputValidator.email(" a@example.com "));
        assertThrows(ValidationException.class, () -> InputValidator.email("a@example"));
        assertThrows(ValidationException.class, () -> InputValidator.email("@example.com"));
    }

    @Test
    @DisplayName("Blank optional fields become null")
    void testOptional() {
        assertNull(InputValidator.optional("   "));
        assertEquals("555-0101", InputValidator.optional(" 555-0101 "));
    }
}
