package com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser;

import com.mentalhealthforum.mentalhealthforum_backend.enums.UserAuditAction;
import com.mentalhealthforum.mentalhealthforum_backend.enums.UserAuditReasonKey;

/**
 * DTO representing a selectable audit reason for a given action type.
 *
 * <p>Reasons are now resolved entirely from {@link UserAuditReasonKey} in code.
 * There is no {@code isActive} flag: reasons are always offered when they are
 * valid for the requested action type and target group. If a reason ever needs
 * to be hidden without deleting the enum constant, that should be introduced
 * as an explicit enum-level concept, not a DTO boolean.
 */
public record UserAuditReasonDefinitionDto(
        UserAuditReasonKey key,                  // EXCEPTIONAL_CONTRIBUTION, etc.
        String description,                     // "Exceptional contribution to the community"
        UserAuditAction actionType,             // PROMOTED, DEMOTED, etc.
        int sortOrder,
        String documentSlug
) {
    /**
     * Default empty constructor for cases where no reason is present.
     */
    public UserAuditReasonDefinitionDto(){
        this(null, null, null, 0, null);
    }

}
