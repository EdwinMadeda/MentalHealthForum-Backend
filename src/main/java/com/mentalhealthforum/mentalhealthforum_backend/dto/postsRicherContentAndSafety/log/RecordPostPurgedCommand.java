package com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.log;

import java.util.UUID;

public record RecordPostPurgedCommand(
        UUID performedBy,
        UUID targetPostId,
        UUID targetThreadId,
        UUID targetUserId,
        UUID reportId,
        PostPurgedMeta metadata
) {
}
