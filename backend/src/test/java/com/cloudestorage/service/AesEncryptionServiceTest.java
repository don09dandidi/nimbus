package com.cloudestorage.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class AesEncryptionServiceTest {

    @Test
    void encryptDecryptRoundTripWithUniqueIvAndTamperDetection() {
        AesEncryptionService aes = new AesEncryptionService(); // folosește directorul de date de test (vezi pom.xml)
        byte[] plain = "date secrete ăîș".getBytes(StandardCharsets.UTF_8);

        byte[] c1 = aes.encrypt(plain);
        byte[] c2 = aes.encrypt(plain);
        assertFalse(java.util.Arrays.equals(c1, c2), "IV unic => ciphertext diferit pentru același conținut");
        assertArrayEquals(plain, aes.decrypt(c1));

        c1[c1.length - 1] ^= 1; // un bit modificat => tag-ul GCM nu se mai verifică
        assertThrows(RuntimeException.class, () -> aes.decrypt(c1));
    }
}
