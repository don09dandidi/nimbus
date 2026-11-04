package com.cloudestorage.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PasswordPolicyTest {

    private final PasswordPolicy policy = new PasswordPolicy();

    @Test
    void loadsBreachedList() {
        assertTrue(policy.breachedListSize() > 200);
    }

    @Test
    void rejectsWeakPasswords() {
        assertThrows(InvalidInputException.class, () -> policy.validate("demo", "scurt1"));          // < 8
        assertThrows(InvalidInputException.class, () -> policy.validate("demo", "doarlitere"));      // fără cifre
        assertThrows(InvalidInputException.class, () -> policy.validate("demo", "test1234"));        // compromisă
        assertThrows(InvalidInputException.class, () -> policy.validate("demo", "Password123"));     // compromisă (case-insensitive)
        assertThrows(InvalidInputException.class, () -> policy.validate("daniel", "daniel-2026!"));  // conține username
        assertThrows(InvalidInputException.class, () -> policy.validate("demo", "a1a1a1a1a1"));      // prea puține caractere distincte
        assertThrows(InvalidInputException.class, () -> policy.validate("demo", "a1".repeat(40)));   // > 72 bytes
    }

    @Test
    void acceptsStrongPassword() {
        assertDoesNotThrow(() -> policy.validate("demo", "Nor-Albastru7"));
    }
}
