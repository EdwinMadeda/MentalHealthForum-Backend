package com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.log;

import java.util.UUID;

// For actions carrying typed snapshot/transition metadata
public record RecordPostEditedCommand(
    UUID performedBy,
    UUID targetPostId,
    UUID targetThreadId,
    UUID targetUserId,
    UUID reportId,
    PostEditedMeta metadata
) {
}
