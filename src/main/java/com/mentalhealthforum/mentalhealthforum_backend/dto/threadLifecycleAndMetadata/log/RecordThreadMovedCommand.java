package com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.log;

import java.util.UUID;

public record RecordThreadMovedCommand(
        UUID performedBy,
        UUID targetThreadId,
        UUID targetUserId,
        UUID targetCategoryId,
        UUID reportId,
        ThreadMovedMeta metadata
) {}
