package com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser.log;

import java.util.UUID;

public record RecordAdminEscalationCommand(
    UUID performedBy,
    UUID targetUserId,
    UUID reportId,
    UUID userAuditLogId,
    AdminEscalationMeta metadata
) {
}
