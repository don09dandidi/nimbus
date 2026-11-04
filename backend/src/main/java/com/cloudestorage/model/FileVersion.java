package com.cloudestorage.model;

import java.time.LocalDateTime;

public record FileVersion(Long id, long fileId, int versionNo, String storedFilename,
                          long fileSize, String contentType, LocalDateTime createdAt, String createdBy) {
}
