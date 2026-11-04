package com.cloudestorage.model;

import java.time.LocalDateTime;

// partajare directă fișier -> alt utilizator (permisiune READ sau WRITE)
public record Share(Long id, long fileId, long ownerId, long sharedWithId,
                    ShareLink.PermissionType permission, LocalDateTime createdAt) {
}
