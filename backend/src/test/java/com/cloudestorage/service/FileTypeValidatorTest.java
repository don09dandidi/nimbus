package com.cloudestorage.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class FileTypeValidatorTest {

    private final FileTypeValidator v = new FileTypeValidator();
    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0, 0, 0, 0, 0};

    private static int status(Runnable r) {
        ApiException e = assertThrows(ApiException.class, r::run);
        return e.getStatus();
    }

    @Test
    void detectsRealTypeFromContent() {
        assertEquals("image/png", v.validateAndDetect("poza.png", PNG));
        assertEquals("image/png", v.validateAndDetect("fara-extensie", PNG));
        assertEquals("application/pdf", v.validateAndDetect("doc.pdf", "%PDF-1.7 ...".getBytes()));
        assertEquals("text/markdown", v.validateAndDetect("note.md", "# Salut ăîșț".getBytes(StandardCharsets.UTF_8)));
        assertEquals("application/octet-stream", v.validateAndDetect("x.bin", new byte[]{0, 1, 2}));
    }

    @Test
    void rejectsExtensionSpoofing() {
        assertEquals(415, status(() -> v.validateAndDetect("poza.png", "nu sunt png".getBytes())));
        assertEquals(415, status(() -> v.validateAndDetect("doc.pdf", PNG)));
    }

    @Test
    void rejectsExecutables() {
        assertEquals(415, status(() -> v.validateAndDetect("factura.pdf", new byte[]{'M', 'Z', 0, 0})));
        assertEquals(415, status(() -> v.validateAndDetect("a.txt", new byte[]{0x7F, 'E', 'L', 'F'})));
        assertEquals(415, status(() -> v.validateAndDetect("run.txt", "#!/bin/sh\necho".getBytes())));
        assertEquals(415, status(() -> v.validateAndDetect("setup.exe", "text".getBytes())));
    }

    @Test
    void onlySafeTypesAreServedInline() {
        assertTrue(FileTypeValidator.isInlineSafe("image/png"));
        assertTrue(FileTypeValidator.isInlineSafe("application/pdf"));
        assertFalse(FileTypeValidator.isInlineSafe("text/html"));
        assertFalse(FileTypeValidator.isInlineSafe("image/svg+xml"));
    }
}
