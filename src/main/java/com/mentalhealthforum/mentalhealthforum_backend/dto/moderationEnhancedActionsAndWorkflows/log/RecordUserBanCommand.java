package com.mentalhealthforum.mentalhealthforum_backend.dto.moderationEnhancedActionsAndWorkflows.log;

import java.util.UUID;

public record RecordUserBanCommand(
        UUID performedBy,
        UUID targetUserId,
        UUID reportId,
        UserBannedMeta metadata
){}
