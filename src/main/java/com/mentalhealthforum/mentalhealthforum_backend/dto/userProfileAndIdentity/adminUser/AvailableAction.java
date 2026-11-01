package com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;

import java.util.List;

/**
 * Represents a non-group action the admin can perform on a user.
 *
 * <p>Counterpart to {@link AssignableGroup} for operations that do not involve
 * assigning a group: enable, disable, and (for pending users) revoke.
 *
 * <p>Only currently-applicable actions are included. If a user is enabled, the
 * list contains {@code DISABLED}; if disabled, {@code ENABLED}. The frontend
 * does not need to filter further.
 *
 * <p>Non-obvious unavailability (last superadmin cannot be disabled, self-disable
 * blocked) is not preemptively signaled here. The corresponding validation
 * methods throw clear errors at mutation time. Preemptive hints add DTO surface
 * without adding information the frontend can act on.
 *
 * @param actionType The action type (ENABLED, DISABLED, INVITE_REVOKED)
 * @param validReasons Reasons valid for this action in this context
 */
public record AvailableAction(
        EnumDetailResponse actionType,
        List<UserAuditReasonDefinitionDto> validReasons
) {}
