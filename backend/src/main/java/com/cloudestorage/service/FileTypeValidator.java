package com.cloudestorage.service;

import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.Set;

// Validează TIPUL REAL al fișierului (semnătura/"magic bytes"), nu doar extensia sau Content-Type-ul declarat de client:
//  - refuză executabile (PE/ELF/Mach-O/scripturi cu shebang) și extensii periculoase;
//  - refuză fișiere a căror extensie pretinde un format (png, pdf...) dar al căror conținut e altceva;
//  - stabilește Content-Type-ul din conținut, nu din declarația clientului.
public class FileTypeValidator {

    private static final Set<String> BLOCKED_EXT = Set.of(
            "exe", "dll", "msi", "bat", "cmd", "com", "scr", "pif", "ps1", "vbs", "vbe", "wsf", "jar", "apk");

    private static final Map<String, String> EXT_TO_TYPE = Map.ofEntries(
            Map.entry("png", "image/png"), Map.entry("jpg", "image/jpeg"), Map.entry("jpeg", "image/jpeg"),
            Map.entry("gif", "image/gif"), Map.entry("webp", "image/webp"), Map.entry("bmp", "image/bmp"),
            Map.entry("pdf", "application/pdf"), Map.entry("zip", "application/zip"),
            Map.entry("gz", "application/gzip"), Map.entry("mp3", "audio/mpeg"), Map.entry("mp4", "video/mp4"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("odt", "application/vnd.oasis.opendocument.text"));

    private static final Map<String, String> TEXT_EXT_TO_TYPE = Map.ofEntries(
            Map.entry("txt", "text/plain"), Map.entry("md", "text/markdown"), Map.entry("csv", "text/csv"),
            Map.entry("json", "application/json"), Map.entry("xml", "application/xml"),
            Map.entry("html", "text/html"), Map.entry("htm", "text/html"), Map.entry("css", "text/css"),
            Map.entry("js", "text/javascript"), Map.entry("svg", "image/svg+xml"), Map.entry("log", "text/plain"));

    // tipuri servite inline (preview); orice altceva se servește doar ca descărcare (attachment)
    private static final Set<String> INLINE_SAFE = Set.of(
            "image/png", "image/jpeg", "image/gif", "image/webp", "image/bmp", "application/pdf",
            "text/plain", "text/markdown", "text/csv", "application/json");

    public static boolean isInlineSafe(String contentType) {
        return contentType != null && INLINE_SAFE.contains(contentType);
    }

    public static boolean isTextLike(String contentType) {
        return contentType != null && (contentType.startsWith("text/") || contentType.equals("application/json")
                || contentType.equals("application/xml"));
    }

    public String validateAndDetect(String filename, byte[] data) {
        String ext = extension(filename);

        if (BLOCKED_EXT.contains(ext)) {
            throw new ApiException(415, "Tipul de fișier ." + ext + " nu este permis");
        }
        if (isExecutable(data)) {
            throw new ApiException(415, "Fișierele executabile nu sunt permise");
        }

        String detected = detect(data);
        String expected = EXT_TO_TYPE.get(ext);

        if (expected != null) {
            boolean zipFamily = "application/zip".equals(detected) && expected.startsWith("application/")
                    && (ext.equals("zip") || ext.equals("docx") || ext.equals("xlsx") || ext.equals("pptx") || ext.equals("odt"));
            if (!zipFamily && !expected.equals(detected)) {
                throw new ApiException(415, "Conținutul fișierului nu corespunde extensiei .{ext}".replace("{ext}", ext));
            }
            return expected;
        }
        if (detected != null) return detected;

        if (looksLikeText(data)) {
            String t = TEXT_EXT_TO_TYPE.get(ext);
            return t != null ? t : "text/plain";
        }
        return "application/octet-stream";
    }

    static String extension(String filename) {
        if (filename == null) return "";
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) return "";
        return filename.substring(dot + 1).toLowerCase();
    }

    private static boolean isExecutable(byte[] d) {
        if (d.length >= 2 && d[0] == 'M' && d[1] == 'Z') return true;                        // Windows PE
        if (d.length >= 4 && d[0] == 0x7F && d[1] == 'E' && d[2] == 'L' && d[3] == 'F') return true; // ELF
        if (d.length >= 4) {                                                                 // Mach-O
            int b0 = d[0] & 0xFF, b1 = d[1] & 0xFF, b2 = d[2] & 0xFF, b3 = d[3] & 0xFF;
            if (b0 == 0xFE && b1 == 0xED && b2 == 0xFA && (b3 == 0xCE || b3 == 0xCF)) return true;
            if (b3 == 0xFE && b2 == 0xED && b1 == 0xFA && (b0 == 0xCE || b0 == 0xCF)) return true;
        }
        return d.length >= 2 && d[0] == '#' && d[1] == '!';                                  // script cu shebang
    }

    private static boolean startsWith(byte[] d, int... sig) {
        if (d.length < sig.length) return false;
        for (int i = 0; i < sig.length; i++) {
            if ((d[i] & 0xFF) != sig[i]) return false;
        }
        return true;
    }

    private static String detect(byte[] d) {
        if (startsWith(d, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) return "image/png";
        if (startsWith(d, 0xFF, 0xD8, 0xFF)) return "image/jpeg";
        if (startsWith(d, 'G', 'I', 'F', '8', '7', 'a') || startsWith(d, 'G', 'I', 'F', '8', '9', 'a')) return "image/gif";
        if (startsWith(d, '%', 'P', 'D', 'F', '-')) return "application/pdf";
        if (startsWith(d, 'B', 'M') && d.length > 14) return "image/bmp";
        if (startsWith(d, 'R', 'I', 'F', 'F') && d.length > 12 && d[8] == 'W' && d[9] == 'E' && d[10] == 'B' && d[11] == 'P') return "image/webp";
        if (startsWith(d, 0x50, 0x4B, 0x03, 0x04) || startsWith(d, 0x50, 0x4B, 0x05, 0x06)) return "application/zip";
        if (startsWith(d, 0x1F, 0x8B)) return "application/gzip";
        if (startsWith(d, 'I', 'D', '3') || startsWith(d, 0xFF, 0xFB)) return "audio/mpeg";
        if (d.length > 12 && d[4] == 'f' && d[5] == 't' && d[6] == 'y' && d[7] == 'p') return "video/mp4";
        return null;
    }

    // text = fără octet NUL și UTF-8 valid în primii 8 KB
    private static boolean looksLikeText(byte[] d) {
        int n = Math.min(d.length, 8192);
        for (int i = 0; i < n; i++) {
            if (d[i] == 0) return false;
        }
        try {
            StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(d, 0, n));
            return true;
        } catch (CharacterCodingException e) {
            // posibil trunchiat în mijlocul unui caracter multi-byte la limita de 8 KB
            return n == 8192 && n < d.length;
        }
    }
}
