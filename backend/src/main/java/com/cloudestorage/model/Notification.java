package com.cloudestorage.model;

import java.time.LocalDateTime;

public record Notification(Long id, long userId, String type, String text, LocalDateTime createdAt, boolean read) {
}
