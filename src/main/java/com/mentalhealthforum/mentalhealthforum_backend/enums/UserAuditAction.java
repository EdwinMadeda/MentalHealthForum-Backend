package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser.GroupContext;
import lombok.Getter;

/**
 * Defines all admin-initiated actions that can be logged in the user audit log.
 *
 * <p>This enum is used for:
 * <ul>
 *   <li>Audit log entries ({@code user_audit_log.action_type})</li>
 *   <li>Filtering history by action type</li>
 *   <li>Frontend display and icons</li>
 * </ul>
 *
 * <p><b>Note:</b> Only admin-initiated changes are tracked. User-initiated changes
 * (login, password change, profile update) are not logged here.
 */
@Getter
public enum UserAuditAction {
    // User lifecycle
    CREATED(
            "Created",
            "A new user invitation was generated, establishing a pending account record within the system."
    ),
    SYNCED(
            "Synced",
            "A pending user account was successfully synchronized and transitioned into an active community member profile."
    ),

    // Group changes (synced users only)
    PROMOTED(
            "Promoted",
            "The user's community group or privileges were elevated to a higher tier."
    ),
    DEMOTED(
            "Demoted",
            "The user's community group or privileges were moved to a lower tier."
    ),

    // Group changes (pending users only)
    GROUP_CHANGED(
            "Group Changed",
            "The user was reassigned between groups or membership tracks while still in a pending state."
    ),

    // Account status
    ENABLED(
            "Enabled",
            "The user account status was enabled, fully restoring their access to the platform."
    ),
    DISABLED(
            "Disabled",
            "The user account status was disabled, temporarily restricting their access to the platform."
    ),

    // Invitation lifecycle
    INVITE_REISSUED(
            "Invitation Reissued",
            "A fresh invitation link and email were re-sent to the recipient."
    ),
    INVITE_REVOKED(
            "Invitation Revoked",
            "An active invitation was cancelled and invalidated before it could be accepted."
    );

    private  final String displayName;
    private  final String description;

    UserAuditAction(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    // Reusable self-mapping method for uniform DTO responses & filters
    public EnumDetailResponse toDetail(){
        return EnumDetailResponse.builder()
                .name(this.name())
                .displayName(this.displayName)
                .description(this.description)
                .build();
    }

    /**
     * Determines the UserAuditAction for a group change.
     */
    public static UserAuditAction forGroupChange(GroupContext context, GroupPath currentGroup, GroupPath targetGroup){

        if(context == GroupContext.REISSUE){
            // Reissue primary action is INVITE_REISSUED
            return INVITE_REISSUED;
        }

        if(context == GroupContext.PENDING){
            return GROUP_CHANGED;
            // Pending update primary action is GROUP_CHANGED
        }

        if(context == GroupContext.SYNCED){
            // Synced users use PROMOTED/DEMOTED
            if (GroupPath.isPromotion(currentGroup, targetGroup)) {
                return PROMOTED;
            }
            else if (GroupPath.isDemotion(currentGroup, targetGroup)) {
                return DEMOTED;
            }
            return GROUP_CHANGED;

        }

        // CREATE context - no reason needed
        return null;

    }

    /**
     * Determines the UserAuditAction for  enabled change.
     */
    public static UserAuditAction forEnabledChange(Boolean isEnabled){
        return isEnabled ? ENABLED : DISABLED;
    }
}
