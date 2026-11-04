package com.cloudestorage.service;

import com.cloudestorage.config.AppConfig;
import com.cloudestorage.model.Session;
import com.cloudestorage.model.User;
import com.cloudestorage.repository.SessionRepository;
import com.cloudestorage.repository.UserRepository;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;

// creează și validează sesiuni — tokenul e opac (nu ține date, doar identifică rândul din DB)
public class SessionService {

    private static final int TOKEN_BYTES = 32;

    private final SessionRepository sessionRepository;
    private final UserRepository userRepository;
    private final SecureRandom random = new SecureRandom();

    public SessionService(SessionRepository sessionRepository, UserRepository userRepository) {
        this.sessionRepository = sessionRepository;
        this.userRepository = userRepository;
    }

    public Session createSession(User user, String ip, String userAgent) {
        byte[] tokenBytes = new byte[TOKEN_BYTES];
        random.nextBytes(tokenBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);

        String ua = userAgent == null ? null : (userAgent.length() > 300 ? userAgent.substring(0, 300) : userAgent);
        Session session = new Session(
                null, token, user.getId(), LocalDateTime.now(),
                LocalDateTime.now().plusHours(AppConfig.SESSION_HOURS), false, ip, ua);

        return sessionRepository.save(session);
    }

    // întoarce userul autentificat dacă tokenul e valid, sau null altfel — apelantul decide ce face
    public User validate(String token) {
        if (token == null) return null;

        Session session = sessionRepository.findByToken(token);
        if (session == null || !session.isValid()) {
            return null;
        }

        return userRepository.findById(session.getUserId());
    }

    public List<Session> listActive(long userId) {
        return sessionRepository.findActiveByUser(userId);
    }

    // revocă sesiunea curentă (logout pe acest device); tokenul null/necunoscut e ignorat
    public void revoke(String token) {
        if (token == null) return;
        sessionRepository.revokeByToken(token);
    }

    public boolean revokeById(long userId, long sessionId) {
        return sessionRepository.revokeById(userId, sessionId);
    }

    public void revokeAllForUser(long userId) {
        sessionRepository.revokeAllForUser(userId);
    }

    public void revokeAllExcept(long userId, String keepToken) {
        sessionRepository.revokeAllExcept(userId, keepToken);
    }

    public User userById(long id) {
        return userRepository.findById(id);
    }
}
