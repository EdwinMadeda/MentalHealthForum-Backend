package com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.log;

import java.util.UUID;

public record RecordPostContentWarningCommand(
        UUID performedBy,
        UUID targetPostId,
        UUID targetThreadId,
        UUID targetUserId,
        UUID reportId,
        PostContentWarningMeta metadata
) {
}
