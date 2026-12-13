package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser.GroupContext;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser.UserAuditReasonDefinitionDto;
import com.mentalhealthforum.mentalhealthforum_backend.enums.docs.Document;
import lombok.Getter;

import java.util.*;

/**
 * Defines the predefined reason keys for audit log entries — the single
 * source of truth for audit reasons. Each key carries its own description,
 * sort order, action type, and (optionally) the current groups, target
 * groups, and operation contexts it is valid for. There is no backing table.
 * Admins may also provide a custom reason alongside a suggested one.
 *
 * <p>The forum has <b>two</b> governing documents:
 *
 * <ul>
 *   <li><b>Community Guidelines</b> — the member-facing document. Describes
 *       expected behaviour: be kind, respect privacy, no unsolicited
 *       diagnosis, respect crisis boundaries. Warm, direct, second person.</li>
 *   <li><b>Code of Conduct</b> — the enforcement-facing document. Describes
 *       how violations are classified and enforced: severity tiers,
 *       enforcement actions, documentation requirements. Formal, third
 *       person, cross-referenced.</li>
 * </ul>
 *
 * <p>{@link #POLICY_VIOLATION} maps to the Guidelines;
 * {@link #CODE_OF_CONDUCT_VIOLATION} to the Code;
 * {@link #POLICY_VIOLATION_INVITE} to the Guidelines for invited users who
 * have not yet agreed to the Code.
 */

@Getter
    public enum UserAuditReasonKey {
    // ============================================================
    // PROMOTED - Trusted Community Members
    // ============================================================
    EXCEPTIONAL_CONTRIBUTION(
            UserAuditAction.PROMOTED,
            "Exceptional contribution to the community",
            10,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    TRUSTED_ESTABLISHED(
            UserAuditAction.PROMOTED,
            "Demonstrated consistent trust over time",
            20,
            Set.of(GroupPath.MEMBERS_ACTIVE, GroupPath.MEMBERS_TRUSTED),
            Set.of(),
            Set.of(),
             null),
    /**
     * Verified professional credentials.
     *
     * <p><b>Admission gate (future build):</b> possible requirements before this
     * reason can promote a user to {@code MODERATORS_PROFESSIONAL}, pending design:
     * <ul>
     *   <li>Professional credentials (license, certification, or equivalent).</li>
     *   <li>Crisis-intervention training (suicide-risk, self-harm, or de-escalation).</li>
     *   <li>Signed scope-of-practice acknowledgement (moderation, not therapy).</li>
     *   <li>Signed confidentiality agreement.</li>
     *   <li>Escalation contact for risk signals.</li>
     *   <li>Reference or nomination from an existing moderator or admin.</li>
     * </ul>
     *
     * <p>Admission is a stage of onboarding, not a separate flow. Artifacts are
     * document-based (signed uploads verified by an admin), not self-declared
     * fields — do not model them as {@code OnboardingPolicy.FieldRequirement}.
     * The admission record and its entity are deferred; design not yet decided.
     */
    PROFESSIONAL_CREDENTIALS(
            UserAuditAction.PROMOTED,
            "Verified professional credentials",
            30,
            Set.of(),
            Set.of(GroupPath.MODERATORS_PROFESSIONAL),
            Set.of(),
            null),
    MODERATOR_NOMINATION(
            UserAuditAction.PROMOTED,
            "Nominated by fellow moderators",
            40,
            Set.of(),
            Set.of(GroupPath.MODERATORS_PEER, GroupPath.MODERATORS_PROFESSIONAL),
            Set.of(),
            null),
    COMMUNITY_BUILDER(
            UserAuditAction.PROMOTED,
            "Built community initiatives",
            50,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    MENTORSHIP(
            UserAuditAction.PROMOTED,
            "Mentored other members",
            60,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    CONSISTENT_CONTRIBUTIONS(
            UserAuditAction.PROMOTED,
            "Consistent contributions over time",
            70,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    LEADERSHIP_QUALITIES(
            UserAuditAction.PROMOTED,
            "Demonstrated leadership qualities",
            80,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    ADMIN_APPOINTMENT(
            UserAuditAction.PROMOTED,
            "Appointed to the administrator tier by an authorized administrator",
            90,
            Set.of(),
            Set.of(GroupPath.ADMINISTRATORS),
            Set.of(),
             null),
    ADMIN_PROMOTION(
            UserAuditAction.PROMOTED,
            "Promoted from administrator to super administrator",
            100,
            Set.of(GroupPath.ADMINISTRATORS),
            Set.of(GroupPath.SUPER_ADMINISTRATORS),
            Set.of(),
             null),
    PEER_SUPPORT_EXCELLENCE(
            UserAuditAction.PROMOTED,
            "Excellence in peer support",
            110,
            Set.of(GroupPath.MEMBERS_TRUSTED, GroupPath.MODERATORS_PROFESSIONAL),
            Set.of(),
            Set.of(),
             null),
    SAFETY_ADVOCATE(
            UserAuditAction.PROMOTED,
            "Advocated for community safety",
            120,
            Set.of(),
            Set.of(),
            Set.of(),
             null),

    // ============================================================
    // DEMOTED - Policy and User-Initiated
    // ============================================================
    POLICY_VIOLATION(
            UserAuditAction.DEMOTED,
            "Violated community guidelines",
            10,
            Set.of(),
            Set.of(),
            Set.of(),
             Document.COMMUNITY_GUIDELINES),
    INACTIVITY(
            UserAuditAction.DEMOTED,
            "Inactive for an extended period",
            20,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    REQUESTED_DEMOTION(
            UserAuditAction.DEMOTED,
            "Requested demotion",
            30,
            Set.of(),
            Set.of(),
            Set.of(),
            null),
    CODE_OF_CONDUCT_VIOLATION(
            UserAuditAction.DEMOTED,
            "Violated the code of conduct",
            40,
            Set.of(),
            Set.of(),
            Set.of(),
             Document.CODE_OF_CONDUCT),
    ROLE_MISMATCH(
            UserAuditAction.DEMOTED,
            "Role no longer aligns with the user's current needs",
            50,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    TEMPORARY_STEP_DOWN(
            UserAuditAction.DEMOTED,
            "Temporarily stepped down for personal reasons",
            60,
            Set.of(),
            Set.of(),
            Set.of(),
             null),

    // ============================================================
    // DISABLED - Safety and Administrative
    // ============================================================
    TEMP_SUSPENSION(
            UserAuditAction.DISABLED,
            "Temporarily suspended pending review",
            10,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    SECURITY_CONCERN(
            UserAuditAction.DISABLED,
            "Flagged for security review (account compromise or unauthorized access)",
            20,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    USER_REQUEST_DISABLE(
            UserAuditAction.DISABLED,
            "Account disabled at the user's request",
            30,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    DUPLICATE_ACCOUNT(
            UserAuditAction.DISABLED,
            "Duplicate account detected",
            40,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    SAFETY_CONCERN(
            UserAuditAction.DISABLED,
            "Flagged for safety review (member welfare or self-harm risk)",
            50,
            Set.of(),
            Set.of(),
            Set.of(),
            null),
    ANONYMIZED_RETAINED(
            UserAuditAction.DISABLED,
            "Account removed; local data retained in anonymized form for safety records",
            60,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    ADMIN_MANUAL_LOCK(
            UserAuditAction.DISABLED,
            "Account manually frozen by an administrator",
            70,
            Set.of(),
            Set.of(),
            Set.of(),
             null),

    // ============================================================
    // ENABLED - Recovery and Resolution
    // ============================================================
    ACCOUNT_RECOVERY(
            UserAuditAction.ENABLED,
            "Account recovered after verification",
            10,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    SUSPENSION_LIFTED(
            UserAuditAction.ENABLED,
            "Suspension period ended (reverses temporary suspension)",
            20,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    ACTION_REVERSED(
            UserAuditAction.ENABLED,
            "Action reversed after review",
            30,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    USER_REQUEST_ENABLE(
            UserAuditAction.ENABLED,
            "Account enabled at the user's request",
            40,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    READY_TO_RETURN(
            UserAuditAction.ENABLED,
            "Ready to return to the community",
            50,
            Set.of(),
            Set.of(),
            Set.of(),
             null),

    // ============================================================
    // GROUP_CHANGED - Administrative
    // ============================================================
    ADMIN_CORRECTION(
            UserAuditAction.GROUP_CHANGED,
            "Administrative correction of an improper group assignment",
            10,
            Set.of(),
            Set.of(),
            Set.of(GroupContext.PENDING),
             null),
    PENDING_TRACK_CHANGED(
            UserAuditAction.GROUP_CHANGED,
            "Pending user moved between onboarding tracks",
            20,
            Set.of(),
            Set.of(GroupPath.MEMBERS_NEW, GroupPath.MODERATORS_PROFESSIONAL),
            Set.of(GroupContext.PENDING),
             null),
    ROLE_REALIGNMENT(
            UserAuditAction.GROUP_CHANGED,
            "Role realigned due to organizational restructuring",
            30,
            Set.of(),
            Set.of(),
            Set.of(GroupContext.SYNCED),
             null),
    SYSTEM_MIGRATION(
            UserAuditAction.GROUP_CHANGED,
            "Group adjusted as part of a system migration",
            40,
            Set.of(),
            Set.of(),
            Set.of(GroupContext.PENDING, GroupContext.SYNCED),
             null),
    ERROR_CORRECTION(
            UserAuditAction.GROUP_CHANGED,
            "Group corrected after a system error",
            50,
            Set.of(),
            Set.of(),
            Set.of(GroupContext.PENDING, GroupContext.SYNCED),
             null),

    // ============================================================
    // INVITE_REISSUED - Invitation Lifecycle
    // ============================================================
    INVITE_EXPIRED(
            UserAuditAction.INVITE_REISSUED,
            "Invitation expired",
            10,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    EMAIL_BOUNCED(
            UserAuditAction.INVITE_REISSUED,
            "Original invitation email bounced",
            20,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    USER_REQUEST_RESEND(
            UserAuditAction.INVITE_REISSUED,
            "Invitation resent at the user's request",
            30,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    ADMIN_CORRECTION_REISSUE(
            UserAuditAction.INVITE_REISSUED,
            "Administrative correction during invite reissue",
            40,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    EMAIL_UPDATED(
            UserAuditAction.INVITE_REISSUED,
            "Invitation resent after updating the recipient's email address",
            50,
            Set.of(),
            Set.of(),
            Set.of(),
             null),

    // ============================================================
    // INVITE_REVOKED - Invitation Cancellation
    // ============================================================
    INVITE_CANCELLED(
            UserAuditAction.INVITE_REVOKED,
            "Invitation cancelled by an administrator",
            10,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    USER_REQUEST_REVOKE(
            UserAuditAction.INVITE_REVOKED,
            "Invitation cancelled at the user's request",
            20,
            Set.of(),
            Set.of(),
            Set.of(),
            null),
    DUPLICATE_INVITE(
            UserAuditAction.INVITE_REVOKED,
            "Duplicate invitation cancelled",
            30,
            Set.of(),
            Set.of(),
            Set.of(),
             null),
    POLICY_VIOLATION_INVITE(
            UserAuditAction.INVITE_REVOKED,
            "Invitation cancelled due to a community guidelines violation",
            40,
            Set.of(),
            Set.of(),
            Set.of(),
            Document.COMMUNITY_GUIDELINES),
    USER_NO_LONGER_INTERESTED(
            UserAuditAction.INVITE_REVOKED,
            "Invitation cancelled — user no longer interested",
            50,
            Set.of(),
            Set.of(),
            Set.of(),
            null),
    USER_REQUEST_PAUSE(
            UserAuditAction.INVITE_REVOKED,
            "Invitation cancelled — user requested a pause before joining",
            60,
            Set.of(),
            Set.of(),
            Set.of(),
            null),

    // ============================================================
    // CREATED - System Action
    // ============================================================
    SYSTEM_AUTO(
            UserAuditAction.CREATED,
            "Account created by an automated system process",
            10,
            Set.of(),
            Set.of(),
            Set.of(),
            null);

    private final UserAuditAction actionType;
    private final String description;
    private final int sortOrder;
    private final Set<GroupPath> validCurrentGroups;
    private final Set<GroupPath> validTargetGroups;
    private final Set<GroupContext> validContexts;
    private final Document documentReference;

    UserAuditReasonKey(
            UserAuditAction actionType,
            String description,
            int sortOrder,
            Set<GroupPath> validCurrentGroups,
            Set<GroupPath> validTargetGroups,
            Set<GroupContext> validContexts,
            Document documentReference
    ) {
        this.actionType = actionType;
        this.description = description;
        this.sortOrder = sortOrder;
        this.validCurrentGroups = validCurrentGroups;
        this.validTargetGroups = validTargetGroups;
        this.validContexts = validContexts;
        this.documentReference = documentReference;
    }

    /**
     * Checks if this reason is valid when the <em>current</em> group is the
     * given group. An empty {@code validCurrentGroups} means no constraint —
     * valid from any current group.
     *
     * <p>Returns {@code false} when a constraint exists but the caller has no
     * current group (null). A constrained reason with no current group cannot
     * be validated, so it is treated as invalid rather than passing silently.
     */
    public boolean isValidForCurrentGroup(GroupPath currentGroup) {
        if (validCurrentGroups.isEmpty()) {
            return true;
        }
        if (currentGroup == null) {
            return false;
        }
        return validCurrentGroups.contains(currentGroup);
    }

    /**
     * Checks if this reason is valid when the <em>target</em> group is the
     * given group. An empty {@code validTargetGroups} means no constraint —
     * valid for any target group.
     *
     * <p>Returns {@code false} when a constraint exists but the caller has no
     * target group (null). A constrained reason with no target group cannot
     * be validated, so it is treated as invalid rather than passing silently.
     */
    public boolean isValidForTargetGroup(GroupPath targetGroup) {
        if (validTargetGroups.isEmpty()) {
            return true;
        }
        if (targetGroup == null) {
            return false;
        }
        return validTargetGroups.contains(targetGroup);
    }

    /**
     * Checks if this reason is valid for the given operation context.
     * An empty {@code validContexts} means no constraint — valid in all contexts.
     */
    public boolean isValidForContext(GroupContext context) {
        if (validContexts.isEmpty()) {
            return true;
        }
        if (context == null) {
            return false;
        }
        return validContexts.contains(context);
    }

    /**
     * Returns the reasons for the given action types that are valid for the
     * given transition (current group → target group) and operation context.
     *
     * <p>The {@code actionTypes} set may contain multiple action types when a
     * transition is ambiguous (e.g., a synced promotion can be logged as
     * {@code PROMOTED} or {@code GROUP_CHANGED}). The returned list is the
     * union of reasons matching any action type in the set, filtered by the
     * current/target/context constraints.
     *
     * <p>{@code currentGroup} and {@code targetGroup} may be {@code null} when
     * the caller does not have that dimension available. Constrained reasons
     * will be filtered out if the corresponding dimension is null.
     */
    public static List<UserAuditReasonDefinitionDto> getValidReasons(
            Set<UserAuditAction> actionTypes,
            GroupPath currentGroup,
            GroupPath targetGroup,
            GroupContext context
    ) {
        if (actionTypes == null || actionTypes.isEmpty()) {
            return List.of();
        }

        // Preserve the order of the action types set (LinkedHashSet iteration order).
        // Reasons are grouped by action type in that order, sorted within each group
        // by sortOrder.
        List<UserAuditAction> actionOrder = new ArrayList<>(actionTypes);

        return Arrays.stream(values())
                .filter(reasonKey -> actionTypes.contains(reasonKey.getActionType()))
                .filter(reasonKey -> reasonKey.isValidForCurrentGroup(currentGroup))
                .filter(reasonKey -> reasonKey.isValidForTargetGroup(targetGroup))
                .filter(reasonKey -> reasonKey.isValidForContext(context))
                .map(UserAuditReasonKey::toDto)
                .sorted(Comparator
                        .comparingInt((UserAuditReasonDefinitionDto dto) ->
                                actionOrder.indexOf(dto.actionType()))
                        .thenComparingInt(UserAuditReasonDefinitionDto::sortOrder)
                )
                .toList();
    }

    public UserAuditReasonDefinitionDto toDto() {
        return new UserAuditReasonDefinitionDto(
                this,
                this.description,
                this.actionType,
                this.sortOrder,
                this.documentReference != null? this.documentReference.getSlug() : null
        );
    }
}
