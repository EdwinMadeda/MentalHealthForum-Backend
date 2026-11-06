package com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserDetails;
import com.mentalhealthforum.mentalhealthforum_backend.enums.UserAuditAction;
import com.mentalhealthforum.mentalhealthforum_backend.enums.UserAuditReasonKey;

import java.time.Instant;

/**
 * DTO representing a single audit log entry for a user.
 *
 * <p>This is the read model for the frontend, containing:
 * <ul>
 *   <li>What action was performed</li>
 *   <li>Previous and new values (raw and display-friendly)</li>
 *   <li>Who performed it</li>
 *   <li>Optional reason (suggested from definitions + custom)</li>
 *   <li>When it happened</li>
 * </ul>
 *
 * <p><b>Note:</b> The suggested reason is resolved from {@link UserAuditReasonKey}
 * in code and is nullable. The custom reason is admin-entered and is also nullable.
 * Both can be present simultaneously.
 */
public record UserHistoryEntry(
        EnumDetailResponse action,                 // PROMOTION, DEMOTION, etc
        UserAuditSnapshot oldValue,             // Raw value (e.g., "/members/new")
        UserAuditSnapshot newValue,             // Raw value (e.g., "/moderators/peer")

        // Who performed the action
        UserDetails performedBy,

        // Who was affected (target user)
        UserDetails targetUser,

        UserAuditReasonDefinitionDto suggestedReason,  // From definitions
        String customReason,                           // Admin's own reason
        Instant timeStamp
) {}
