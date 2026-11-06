package com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser;

import com.mentalhealthforum.mentalhealthforum_backend.enums.GroupPath;
import com.mentalhealthforum.mentalhealthforum_backend.enums.UserAuditReasonKey;
import com.mentalhealthforum.mentalhealthforum_backend.validation.group.ValidAssignableGroup;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AdministrativeCorrectionRequest(
        @NotNull(message = "Group assignment is required.")
        @ValidAssignableGroup
        GroupPath targetGroup,           // The target group (required)

        @NotNull(message = "A reason is required for administrative corrections")
        UserAuditReasonKey reasonKey,   // Reason (required)

        @Size(max = 500, message = "Custom reason cannot exceed 500 characters")
        String customReason,

        @NotNull(message = "Acknowledgment is required")
        Boolean acknowledged   // speed bump — frontend requires confirmation
) {}
