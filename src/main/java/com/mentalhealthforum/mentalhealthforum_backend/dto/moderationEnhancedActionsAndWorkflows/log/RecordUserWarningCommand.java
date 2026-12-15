package com.mentalhealthforum.mentalhealthforum_backend.dto.moderationEnhancedActionsAndWorkflows.log;

import java.util.UUID;

public record RecordUserWarningCommand(
        UUID performedBy,
        UUID targetUserId,
        UUID targetPostId,
        UUID targetThreadId,
        UUID reportId,
        UserWarnedMeta metadata
){}
