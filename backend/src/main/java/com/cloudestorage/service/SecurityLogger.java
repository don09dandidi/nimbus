package com.cloudestorage.service;

import com.google.gson.Gson;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

// Jurnal de securitate: o linie JSON per eveniment, în data/security.log și pe stdout.
// Formatul JSON-lines poate fi ingerat direct de Wazuh (<localfile><log_format>json</log_format>) sau Filebeat.
public class SecurityLogger {

    private final Path file;
    private final Gson gson = new Gson();

    public SecurityLogger(String path) {
        this.file = Path.of(path);
        try {
            if (file.getParent() != null) Files.createDirectories(file.getParent());
        } catch (IOException e) {
            throw new RuntimeException("Nu s-a putut crea directorul pentru log-ul de securitate: " + e.getMessage(), e);
        }
    }

    public void log(String event, Long userId, String ip, String detail) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("ts", OffsetDateTime.now().toString());
        entry.put("app", "cloudestorage");
        entry.put("event", event);
        entry.put("userId", userId);
        entry.put("ip", ip);
        entry.put("detail", detail);
        String line = gson.toJson(entry); // JSON escapează newline-urile => fără injecție de linii false în log
        System.out.println("[SECURITY] " + line);
        synchronized (this) {
            try {
                Files.writeString(file, line + System.lineSeparator(), StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                System.err.println("Nu s-a putut scrie în log-ul de securitate: " + e.getMessage());
            }
        }
    }
}
