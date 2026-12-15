package com.mentalhealthforum.mentalhealthforum_backend.dto.moderationEnhancedActionsAndWorkflows.log;

import java.util.UUID;

public record RecordUserUnsuspendCommand(
        UUID performedBy,
        UUID targetUserId,
        UUID targetPostId,
        UUID targetThreadId,
        UUID reportId,
        UserUnsuspendedMeta metadata
){}
