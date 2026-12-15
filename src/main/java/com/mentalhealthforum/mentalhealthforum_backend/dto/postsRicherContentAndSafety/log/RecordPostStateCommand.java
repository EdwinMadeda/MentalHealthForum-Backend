package com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.log;

import java.util.UUID;

// For actions with no metadata payload (POST_DELETED, POST_RESTORED, POST_FLAGGED if flag entity exists)
public record RecordPostStateCommand(
    UUID performedBy,
    UUID targetPostId,
    UUID targetThreadId,
    UUID targetUserId,
    UUID reportId
) {}
