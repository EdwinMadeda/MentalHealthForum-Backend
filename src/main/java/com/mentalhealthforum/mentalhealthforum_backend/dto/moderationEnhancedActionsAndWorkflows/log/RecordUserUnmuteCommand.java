package com.mentalhealthforum.mentalhealthforum_backend.dto.moderationEnhancedActionsAndWorkflows.log;

import java.util.UUID;

public record RecordUserUnmuteCommand(
        UUID performedBy,
        UUID targetUserId,
        UUID reportId,
        UserUnmutedMeta metadata
){}
