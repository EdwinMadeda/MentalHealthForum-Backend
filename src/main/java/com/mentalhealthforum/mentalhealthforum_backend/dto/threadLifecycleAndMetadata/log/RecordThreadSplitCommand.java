package com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.log;

import java.util.UUID;

public record RecordThreadSplitCommand(
        UUID performedBy,
        UUID targetThreadId,
        UUID targetUserId,
        UUID reportId,
        ThreadSplitMeta metadata
) {
}
