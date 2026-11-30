package com.revature.banking.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class PasswordHasherTest {

    @Test
    @DisplayName("US-04: only the correct password matches the hash")
    void testVerify() {
        String hash = PasswordHasher.hash("Passw0rd1");
        assertTrue(PasswordHasher.verify("Passw0rd1", hash));
        assertFalse(PasswordHasher.verify("passw0rd1", hash));
    }

    @Test
    @DisplayName("US-04: the hash is not the plain password, and the same password gives different hashes")
    void testHashIsSalted() {
        String first = PasswordHasher.hash("Passw0rd1");
        String second = PasswordHasher.hash("Passw0rd1");
        assertFalse(first.contains("Passw0rd1"));
        assertNotEquals(first, second);
    }

    @Test
    @DisplayName("Values that are not valid hashes never match")
    void testInvalidHash() {
        assertFalse(PasswordHasher.verify("Passw0rd1", null));
        assertFalse(PasswordHasher.verify("Passw0rd1", "Passw0rd1"));
    }
}
