package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser.GroupContext;
import lombok.Getter;

import java.util.LinkedHashSet;
import java.util.List;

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
            "The user's group was changed for an administrative reason rather than a standard promotion or demotion."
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
     * Determines the set of {@link UserAuditAction}s applicable to a group
     * change in the given context.
     *
     * <p>For {@code SYNCED} promotions and demotions, the set contains both the
     * hierarchy action ({@link #PROMOTED} or {@link #DEMOTED}) and
     * {@link #GROUP_CHANGED}. This enables the admin to log a valid single-step
     * transition as a relabeled correction (e.g., selecting a
     * {@code GROUP_CHANGED}-typed reason such as {@code ROLE_REALIGNMENT}
     * instead of a {@code PROMOTED}-typed reason).
     *
     * <p><b>Iteration order guarantee:</b> the returned {@link LinkedHashSet}
     * inserts the hierarchy action first. Callers relying on
     * {@code iterator().next()} to return the hierarchy action (e.g., for
     * defaulting when no reason is provided) are safe.
     *
     * <p>For {@code PENDING} and {@code REISSUE} contexts, the set is a
     * singleton. For same-group transitions (which should not reach this method
     * in normal operation), the set is empty.
     */
    public static LinkedHashSet<UserAuditAction> forGroupChange(GroupContext context, GroupPath currentGroup, GroupPath targetGroup){

        if(context == GroupContext.REISSUE){
            // Reissue primary action is INVITE_REISSUED
            return new LinkedHashSet<>(List.of(INVITE_REISSUED));
        }

        if(context == GroupContext.PENDING){
            return new LinkedHashSet<>(List.of(GROUP_CHANGED));
            // Pending update primary action is GROUP_CHANGED
        }

        if(context == GroupContext.SYNCED){
            // Synced users primary action is PROMOTED/DEMOTED
            if (GroupPath.isPromotion(currentGroup, targetGroup)) {
                return new LinkedHashSet<>(List.of(PROMOTED, GROUP_CHANGED));
            }
            else if (GroupPath.isDemotion(currentGroup, targetGroup)) {
                return new LinkedHashSet<>(List.of(DEMOTED, GROUP_CHANGED));
            }

            // Same-group transition — should not reach here in normal operation.
            return new LinkedHashSet<>();

        }

        // CREATE context - no reason needed
        return new LinkedHashSet<>();

    }

    /**
     * Determines the UserAuditAction for  enabled change.
     */
    public static UserAuditAction forEnabledChange(Boolean isEnabled){
        return isEnabled ? ENABLED : DISABLED;
    }
}
