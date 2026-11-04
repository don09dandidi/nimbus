package com.cloudestorage.model;

import java.time.LocalDateTime;

public record Folder(Long id, long ownerId, String name, Long parentId,
                     LocalDateTime createdAt, LocalDateTime deletedAt) {
}
