package com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.log;

import java.util.UUID;

/**
 * For thread lifecycle/structure actions with no extra metadata payload
 * (e.g., lock/unlock, soft-delete/delete/restore, archive/unarchive, feature/unfeature, sticky toggle).
 */
public record RecordThreadContentWarningCommand(
        UUID performedBy,
        UUID targetThreadId,
        UUID targetUserId,
        UUID reportId,
        ThreadContentWarningMeta metadata
) {}
