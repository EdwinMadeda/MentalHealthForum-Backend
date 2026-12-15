package com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.log;

import java.util.UUID;

public record RecordThreadTypeChangedCommand(
        UUID performedBy,
        UUID targetThreadId,
        UUID targetUserId,
        UUID reportId,
        ThreadTypeChangedMeta metadata
) {}
