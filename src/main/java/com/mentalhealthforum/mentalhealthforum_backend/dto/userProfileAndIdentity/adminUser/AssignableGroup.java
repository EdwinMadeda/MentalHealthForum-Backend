package com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.GroupPathDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.enums.GroupPath;
import com.mentalhealthforum.mentalhealthforum_backend.enums.UserAuditAction;

import java.util.List;

/**
 * Represents a group available for assignment in dropdowns.
 *
 * @param group The enum name (e.g., "MEMBERS_NEW"), path (e.g., "/members/new"), human-readable name (e.g., "New members") & description
 * @param isCurrent Whether this is the user's current group
 * @param action PROMOTE, DEMOTE, CORRECT, SAME
 * @param expectedAuditAction Audit action expected upon transition detail
 * @param validReasons Pre-filtered valid reasons for this exact group
 * @param warningMessage Optional warning message (null if no warning)
 */
public record AssignableGroup(
        GroupPathDetailResponse group,
        boolean isCurrent,
        EnumDetailResponse action,
        EnumDetailResponse expectedAuditAction,      // Can be multiples
        List<UserAuditReasonDefinitionDto> validReasons,
        String warningMessage
) {
    public AssignableGroup(GroupPath groupPath){
        this(groupPath, false);
    }

    // Convenience constructor for default "SAME" state with no actions/reasons needed
    public AssignableGroup(GroupPath groupPath, boolean isCurrent){
        this (
                groupPath.toDetailedResponse(),
                isCurrent,
                ActionType.SAME.toDetail(),
                null,
                List.of(),
                null
        );
    }

    // Full constructor for state transitions (Promote, Demote, Correct)
    public AssignableGroup(
            GroupPath groupPath,
            boolean isCurrent,
            ActionType action,
            UserAuditAction expectedAuditActionEnum,
            List<UserAuditReasonDefinitionDto> validReasons,
            String warningMessage
    ){
        this (
                groupPath.toDetailedResponse(),
                isCurrent,
                action != null ? action.toDetail() : null,
                expectedAuditActionEnum != null ? expectedAuditActionEnum.toDetail() : null,
                validReasons != null ? validReasons : List.of(),
                warningMessage
        );
    }

}
