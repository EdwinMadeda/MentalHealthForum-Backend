package com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.enums.UserAuditReasonKey;

import java.util.UUID;

public record UserAuditReasonDefinitionDto(
        UUID id,
        UserAuditReasonKey key,                  // EXCEPTIONAL_CONTRIBUTION, etc.
        String description,                     // "Exceptional contribution to the community"
        EnumDetailResponse actionType,             // PROMOTED, DEMOTED, etc.
        boolean isActive,
        int sortOrder
) {
    /**
     * Default empty constructor for cases where no reason is present.
     */
    public UserAuditReasonDefinitionDto(){
        this(null, null, null, null, false, 0);
    }
}
