package com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.log;

import java.util.UUID;

public record RecordThreadMergedCommand(
        UUID performedBy,
        UUID targetThreadId,
        UUID targetUserId,
        UUID reportId,
        ThreadMergedMeta metadata
) {}
