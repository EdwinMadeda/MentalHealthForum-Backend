package com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.GroupPathDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.enums.GroupPath;
import com.mentalhealthforum.mentalhealthforum_backend.enums.UserAuditAction;

import java.util.List;
import java.util.Set;

/**
 * Represents a group available for assignment in dropdowns.
 *
 * @param group The enum name (e.g., "MEMBERS_NEW"), path (e.g., "/members/new"), human-readable name (e.g., "New members") & description
 * @param isCurrent Whether this is the user's current group
 * @param action PROMOTE, DEMOTE, CORRECT, SAME
 * @param expectedAuditActions Audit actions expected upon transition (may be multiple for ambiguous transitions)
 * @param validReasons Pre-filtered valid reasons for this exact group
 * @param warningMessage Optional warning message (null if no warning)
 */
public record AssignableGroup(
        GroupPathDetailResponse group,
        boolean isCurrent,
        EnumDetailResponse action,
        List<EnumDetailResponse> expectedAuditActions,      // Can be multiples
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
            Set<UserAuditAction> expectedAuditActionEnums,
            List<UserAuditReasonDefinitionDto> validReasons,
            String warningMessage
    ){
        this (
                groupPath.toDetailedResponse(),
                isCurrent,
                action != null ? action.toDetail() : null,
                expectedAuditActionEnums != null
                        ? expectedAuditActionEnums.stream().map(UserAuditAction::toDetail).toList()
                        : List.of(),
                validReasons != null ? validReasons : List.of(),
                warningMessage
        );
    }

}
