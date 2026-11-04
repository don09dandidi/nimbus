package com.cloudestorage.model;

import java.time.LocalDateTime;

public record Comment(Long id, long fileId, long userId, String username, String text, LocalDateTime createdAt) {
}
