package com.cloudestorage.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FileServiceTest {

    @Test
    void sanitizesUserControlledFilenames() {
        assertEquals("passwd", FileService.sanitizeFilename("../../etc/passwd"));
        assertEquals("a.txt", FileService.sanitizeFilename("C:\\Users\\x\\a.txt"));
        assertEquals("ab.txt", FileService.sanitizeFilename("a\r\nb.txt"));
        assertEquals("fisier", FileService.sanitizeFilename("   "));
        assertEquals(255, FileService.sanitizeFilename("x".repeat(400)).length());
    }

    @Test
    void accessLevelsAreOrdered() {
        assertTrue(FileService.Access.OWNER.atLeast(FileService.Access.WRITE));
        assertTrue(FileService.Access.WRITE.atLeast(FileService.Access.READ));
        assertFalse(FileService.Access.READ.atLeast(FileService.Access.WRITE));
    }
}
