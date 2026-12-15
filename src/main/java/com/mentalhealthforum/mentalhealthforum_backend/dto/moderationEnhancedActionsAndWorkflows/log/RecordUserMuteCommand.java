package com.mentalhealthforum.mentalhealthforum_backend.dto.moderationEnhancedActionsAndWorkflows.log;

import java.util.UUID;

public record RecordUserMuteCommand(
        UUID performedBy,
        UUID targetUserId,
        UUID reportId,
        UserMutedMeta metadata
){}
