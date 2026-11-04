package com.cloudestorage.service;

import com.cloudestorage.model.User;
import com.cloudestorage.repository.DeviceRepository;
import com.cloudestorage.repository.NotificationRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

// Detectează autentificarea de pe un dispozitiv necunoscut (amprentă = SHA-256 din User-Agent)
// și alertează utilizatorul printr-o notificare + eveniment în jurnalul de securitate.
public class DeviceService {

    private final DeviceRepository devices;
    private final NotificationRepository notifications;
    private final SecurityLogger securityLog;

    public DeviceService(DeviceRepository devices, NotificationRepository notifications, SecurityLogger securityLog) {
        this.devices = devices;
        this.notifications = notifications;
        this.securityLog = securityLog;
    }

    public void onLogin(User user, String ip, String userAgent) {
        String ua = userAgent == null ? "" : userAgent;
        String fp = sha256(ua);
        if (devices.exists(user.getId(), fp)) {
            devices.touch(user.getId(), fp, ip);
            return;
        }
        boolean firstEver = devices.countForUser(user.getId()) == 0;
        devices.insert(user.getId(), fp, ip);
        if (!firstEver) {
            String shortUa = ua.isEmpty() ? "necunoscut" : (ua.length() > 80 ? ua.substring(0, 80) + "…" : ua);
            notifications.create(user.getId(), "security",
                    "Autentificare de pe un dispozitiv nou: " + shortUa + " (IP " + ip + "). Dacă nu ai fost tu, schimbă parola și deconectează toate sesiunile.");
            securityLog.log("NEW_DEVICE_LOGIN", user.getId(), ip, "ua=" + shortUa);
        }
    }

    private static String sha256(String s) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : h) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }
}
