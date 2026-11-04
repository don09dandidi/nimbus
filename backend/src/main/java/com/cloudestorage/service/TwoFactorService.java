package com.cloudestorage.service;

import com.cloudestorage.config.AppConfig;
import com.cloudestorage.model.User;
import com.cloudestorage.repository.UserRepository;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// 2FA TOTP: secretul e criptat cu cheia master înainte de a fi scris în DB (un dump al bazei de date nu expune secretele)
public class TwoFactorService {

    public record Setup(String secret, String otpauthUri) {}

    private final TotpService totp;
    private final EncryptionService encryption;
    private final UserRepository userRepository;
    // anti-replay: un cod TOTP deja folosit (același pas de timp) nu mai e acceptat a doua oară
    private final Map<Long, Long> lastUsedStep = new ConcurrentHashMap<>();

    public TwoFactorService(TotpService totp, EncryptionService encryption, UserRepository userRepository) {
        this.totp = totp;
        this.encryption = encryption;
        this.userRepository = userRepository;
    }

    // generează un secret nou (încă neactivat) — se activează doar după confirmarea cu un cod valid
    public Setup beginSetup(User user) {
        if (user.isTwoFactorEnabled()) {
            throw new ApiException(409, "2FA este deja activ");
        }
        String secret = totp.generateSecret();
        userRepository.updateTwoFactor(user.getId(), encryptSecret(secret), false);
        return new Setup(secret, totp.otpauthUri(AppConfig.ISSUER, user.getUsername(), secret));
    }

    public void confirmSetup(User user, String code) {
        if (user.isTwoFactorEnabled()) {
            throw new ApiException(409, "2FA este deja activ");
        }
        if (user.getTwoFactorSecret() == null) {
            throw new ApiException(400, "Inițiază mai întâi configurarea 2FA");
        }
        if (!checkCode(user, code)) {
            throw new ApiException(400, "Cod incorect");
        }
        userRepository.updateTwoFactor(user.getId(), user.getTwoFactorSecret(), true);
    }

    // verificare la login (și la dezactivare)
    public boolean verify(User user, String code) {
        if (user.getTwoFactorSecret() == null) return false;
        return checkCode(user, code);
    }

    public void disable(User user) {
        userRepository.updateTwoFactor(user.getId(), null, false);
        lastUsedStep.remove(user.getId());
    }

    private boolean checkCode(User user, String code) {
        String secret = decryptSecret(user.getTwoFactorSecret());
        long step = totp.matchingStep(secret, code, System.currentTimeMillis());
        if (step < 0) return false;
        synchronized (this) {
            Long last = lastUsedStep.get(user.getId());
            if (last != null && step <= last) return false; // replay
            lastUsedStep.put(user.getId(), step);
        }
        return true;
    }

    private String encryptSecret(String secret) {
        byte[] enc = encryption.encrypt(secret.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(enc);
    }

    private String decryptSecret(String stored) {
        byte[] dec = encryption.decrypt(Base64.getDecoder().decode(stored));
        return new String(dec, StandardCharsets.UTF_8);
    }
}
