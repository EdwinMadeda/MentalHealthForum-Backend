package com.mentalhealthforum.mentalhealthforum_backend.dto.moderationEnhancedActionsAndWorkflows.log;

import java.util.UUID;

public record RecordUserSuspendCommand(
        UUID performedBy,
        UUID targetUserId,
        UUID reportId,
        UserSuspendedMeta metadata
){}

