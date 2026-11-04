package com.cloudestorage.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

// Politică de parole: lungime, complexitate minimă și verificare împotriva unei liste de parole
// frecvent compromise (resursa common-passwords.txt, comparație offline — parola nu părăsește serverul).
public class PasswordPolicy {

    public static final int MIN_CHARS = 8;
    // BCrypt ignoră tot ce depășește 72 de bytes — refuzăm explicit în loc să trunchiem silențios
    public static final int MAX_BYTES = 72;

    private final Set<String> breached = new HashSet<>();

    public PasswordPolicy() {
        try (InputStream in = PasswordPolicy.class.getResourceAsStream("/common-passwords.txt")) {
            if (in != null) {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        String p = line.trim().toLowerCase();
                        if (!p.isEmpty()) breached.add(p);
                    }
                }
            }
        } catch (IOException e) {
            throw new RuntimeException("Nu s-a putut încărca lista de parole compromise: " + e.getMessage(), e);
        }
    }

    public int breachedListSize() {
        return breached.size();
    }

    public void validate(String username, String password) {
        if (password == null || password.length() < MIN_CHARS) {
            throw new InvalidInputException("Parola trebuie să aibă cel puțin " + MIN_CHARS + " caractere");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new InvalidInputException("Parola este prea lungă (maxim " + MAX_BYTES + " bytes)");
        }
        boolean hasLetter = password.chars().anyMatch(Character::isLetter);
        boolean hasNonLetter = password.chars().anyMatch(c -> !Character.isLetter(c));
        if (!hasLetter || !hasNonLetter) {
            throw new InvalidInputException("Parola trebuie să conțină și litere, și cifre/simboluri");
        }
        String lower = password.toLowerCase();
        if (breached.contains(lower)) {
            throw new InvalidInputException("Această parolă apare în liste de parole compromise — alege alta");
        }
        if (username != null && !username.isBlank() && lower.contains(username.toLowerCase())) {
            throw new InvalidInputException("Parola nu poate conține username-ul");
        }
        if (password.chars().distinct().count() < 4) {
            throw new InvalidInputException("Parola este prea simplă (prea puține caractere diferite)");
        }
    }
}
