package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.ViewerContext;
import com.mentalhealthforum.mentalhealthforum_backend.dto.moderationEnhancedActionsAndWorkflows.ModerationActionDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.exception.error.ApiException;
import lombok.Getter;
import reactor.core.publisher.Mono;

import java.util.Set;

/**
 * <h2>Future: the {@code apply} mechanism</h2>
 *
 * <p>When the moderation log is built, each action may gain an
 * {@code apply} method that:
 * <ol>
 *   <li>Validates the reason (against the action's valid reasons, if any).</li>
 *   <li>Calls the underlying admin operation (e.g., a fine-grained method
 *       on {@code AdminUserServiceImpl}).</li>
 *   <li>Logs to {@code user_audit_log} (via the admin operation if it applies).</li>
 *   <li>Logs to {@code moderation_log} (when it exists), with
 *       {@code relatedAuditLogId} pointing to the user audit entry.</li>
 * </ol>
 *
 * <p>The orchestrator (e.g., {@code ContentReportServiceImpl}) calls
 * {@code apply} — it does not log directly. The action method owns the
 * orchestration and the logging.
 *
 * <p><b>Cross-reference options (undecided):</b> the relationship between
 * {@code ModerationAction} and {@code UserAuditReasonKey} may eventually be
 * expressed as:
 * <ol>
 *   <li>A {@code Set<UserAuditReasonKey>} field on {@code ModerationAction}
 *       (rejected for now — pollutes the larger enum).</li>
 *   <li>A hint on {@code UserAuditReasonKey} (the
 *       {@code mayBeModerationTriggered} field — added in the current sweep).</li>
 * </ol>
 *
 * <p>Neither is settled. The decision waits for the moderation log design.
 * See {@code ADMIN_AUDIT_ARCHITECTURE.md} § 7 for the deferred item.
 */

@Getter
public enum ModerationAction {

    // Content actions
    POST_DELETED(
            "Delete post",
            "Remove a post from public view.",
            "A post was removed to help maintain a safe and supportive space for everyone.",
            GroupPath.MODERATORS
    ),
    POST_EDITED(
            "Edit post",
            "Moderator edit to align content with community norms.",
            "A minor adjustment was made to this post to ensure alignment with community interaction norms.",
            GroupPath.MODERATORS
    ),
    POST_FLAGGED(
            "Flag post",
            "Mark post for supportive team review.",
            "This post has been flagged for review by our moderation team.",
            GroupPath.MODERATORS),
    POST_CONTENT_WARNING_ADDED(
            "Add content warning",
            "Apply a content warning overlay to a post.",
            "A content warning overlay was added to help members make informed choices before reading.",
            GroupPath.MODERATORS),
    POST_RESTORED(
            "Restore post",
            "Restore a previously removed post.",
            "Post was reviewed and restored to the conversation.",
            GroupPath.MODERATORS),
    POST_PERMANENTLY_DELETED(
            "Permanently delete post",
            "Purge a post permanently from storage.",
            "A post was permanently removed from storage.",
            GroupPath.ADMINISTRATORS),
    VIEW_DELETED_POSTS(
            "View deleted posts",
            "Access log of deleted posts.",
            "Accessed the deleted posts audit log.",
            GroupPath.MODERATORS),

    // Thread actions
    THREAD_LOCKED(
            "Pause new replies",
            "Pause new contributions on a thread.",
            "New contributions have been paused on this thread to allow time for reflection and care.",
            GroupPath.MODERATORS),
    THREAD_UNLOCKED(
            "Resume replies",
            "Reopen a thread for ongoing discussion.",
            "This thread is now open for ongoing conversation.",
            GroupPath.MODERATORS),
    THREAD_SOFT_DELETED(
            "Soft delete thread",
            "Remove thread from public lists.",
            "This thread was removed from public view to support community guidelines.",
            GroupPath.MODERATORS),
    THREAD_DELETED(
            "Delete thread",
            "Remove thread.",
            "This thread was removed.",
            GroupPath.MODERATORS),
    THREAD_RESTORED(
            "Restore thread",
            "Restore a hidden thread.",
            "This thread was restored to active visibility.",
            GroupPath.MODERATORS),
    THREAD_MOVED(
            "Move thread",
            "Relocate thread to a more fitting category.",
            "This thread was moved to a category where it can receive the most relevant peer support.",
            GroupPath.MODERATORS),
    THREAD_MERGED(
            "Merge threads",
            "Combine related discussions into a single conversation.",
            "This thread was combined with an ongoing discussion on the same topic.",
            GroupPath.ADMINISTRATORS),
    THREAD_SPLIT(
            "Split thread",
            "Separate distinct thoughts into a new thread.",
            "A new thread was created from this conversation to give these thoughts dedicated focus.",
            GroupPath.ADMINISTRATORS),
    THREAD_ARCHIVED(
            "Archive thread",
            "Move inactive thread to search-only archive.",
            "This thread was moved to the community archive.",
            GroupPath.MODERATORS),
    THREAD_UNARCHIVED(
            "Unarchive thread",
            "Return an archived thread to active status.",
            "This thread was restored from the archive.",
            GroupPath.MODERATORS),
    THREAD_FEATURED(
            "Highlight thread",
            "Highlight a thread in community features.",
            "This thread was highlighted to share helpful insights with the wider community.",
            GroupPath.ADMINISTRATORS),
    THREAD_UNFEATURED(
            "Remove highlight",
            "Remove highlight status from a thread.",
            "This thread is no longer highlighted in featured discussions.",
            GroupPath.ADMINISTRATORS),
    THREAD_TYPE_CHANGED(
            "Change thread type",
            "Update thread format type.",
            "The thread format type was updated.",
            GroupPath.MODERATORS),
    THREAD_STICKY_TOGGLED(
            "Toggle sticky status",
            "Pin or unpin a thread to top of list.",
            "The pinned status of this thread was updated.",
            GroupPath.MODERATORS),
    THREAD_METADATA_EDITED(
            "Edit thread metadata",
            "Update thread title or metadata.",
            "Thread metadata was updated.",
            GroupPath.MODERATORS),
    THREAD_CONTENT_WARNING_ADDED(
            "Add content warning to thread",
            "Apply a content warning overlay to a thread.",
            "A content warning overlay was added to this thread.",
            GroupPath.MODERATORS),
    THREAD_PERMANENTLY_DELETED(
            "Permanently delete thread",
            "Purge thread permanently from storage.",
            "A thread was permanently removed from storage.",
            GroupPath.ADMINISTRATORS),
    VIEW_DELETED_THREADS(
            "View deleted threads",
            "Access log of deleted threads.",
            "Accessed the deleted threads audit log.",
            GroupPath.MODERATORS),

    // TODO: Refactor constant name to THREAD_HELPFUL_RESPONSE_SET in future migration
    THREAD_BEST_ANSWER_SET(
            "Mark helpful response",
            "Highlight a helpful community contribution.",
            "A contribution in this thread was highlighted for its helpful perspective.",
            GroupPath.MODERATORS),
    // TODO: Refactor constant name to THREAD_HELPFUL_RESPONSE_CLEARED in future migration
    THREAD_BEST_ANSWER_CLEARED(
            "Clear helpful response",
            "Remove helpful contribution highlight.",
            "The helpful contribution highlight was removed.",
            GroupPath.MODERATORS),

    // Category actions
    CATEGORY_CREATED(
            "Create category",
            "Add a new discussion category.",
            "A new discussion category was created.",
            GroupPath.ADMINISTRATORS),
    CATEGORY_UPDATED(
            "Update category",
            "Modify category details or settings.",
            "Category details were updated.",
            GroupPath.ADMINISTRATORS),
    CATEGORY_SOFT_DELETED(
            "Soft Delete category",
            "Hide a category from main navigation.",
            "A category was removed from navigation.",
            GroupPath.ADMINISTRATORS),
    CATEGORY_REACTIVATED(
            "Reactivate category",
            "Restore an inactive category.",
            "A category was restored to active visibility.",
            GroupPath.ADMINISTRATORS),
    CATEGORY_PURGED(
            "Purge category",
            "Permanently remove a category.",
            "A category was permanently removed.",
            GroupPath.ADMINISTRATORS),
    CATEGORY_VIEW_INACTIVE(
            "View inactive categories",
            "Browse hidden categories.",
            "Accessed inactive categories log.",
            GroupPath.ADMINISTRATORS),
    CATEGORY_ACCESS_CHANGED(
            "Change category access",
            "Modify permission requirements for category.",
            "Category access permissions were updated.",
            GroupPath.ADMINISTRATORS),
    CATEGORY_PURGE_OLD(
            "Purge old inactive categories",
            "Bulk purge legacy inactive categories.",
            "Legacy inactive categories were purged.",
            GroupPath.ADMINISTRATORS),

    // Tag management actions
    CATEGORY_TAG_CREATED(
            "Create tag",
            "Add a new tag option.",
            "A new tag option was created.",
            GroupPath.ADMINISTRATORS),
    CATEGORY_TAG_UPDATED(
            "Update tag",
            "Modify tag label or details.",
            "Tag details were updated.",
            GroupPath.ADMINISTRATORS),
    CATEGORY_TAG_DELETED(
            "Delete tag",
            "Remove a tag option.",
            "A tag option was removed.",
            GroupPath.ADMINISTRATORS),

    // Tag assignment actions
    CATEGORY_TAG_ASSIGNED(
            "Assign tag to category",
            "Associate tag with category.",
            "A tag was assigned to a category.",
            GroupPath.ADMINISTRATORS),
    CATEGORY_TAG_UNASSIGNED(
            "Remove tag from category",
            "Unlink tag from category.",
            "A tag was unassigned from a category.",
            GroupPath.ADMINISTRATORS),
    CATEGORY_TAG_REPLACED(
            "Replace all category tags",
            "Overwrite category tag assignments.",
            "Category tag assignments were updated.",
            GroupPath.ADMINISTRATORS),

    // User actions & management
    USER_WARNED(
            "Send guidance",
            "Offer supportive guidance regarding community norms.",
            "Our team shared a private note regarding community participation expectations.",
            GroupPath.MODERATORS),
    USER_MUTED(
            "Pause posting privileges",
            "Temporarily pause member posting capabilities.",
            "Posting privileges have been temporarily paused to allow for a brief pause and reset.",
            GroupPath.MODERATORS),
    USER_UNMUTED(
            "Restore posting privileges",
            "Restore active member posting capabilities.",
            "Your posting privileges have been fully restored. Welcome back to the conversation.",
            GroupPath.MODERATORS),
    USER_SUSPENDED(
            "Pause account access",
            "Temporarily pause account access.",
            "Account access is temporarily paused while our team reviews recent activity.",
            GroupPath.ADMINISTRATORS),
    USER_UNSUSPENDED(
            "Restore account access",
            "Restore account access.",
            "Your account access has been restored.",
            GroupPath.ADMINISTRATORS),
    USER_BANNED(
            "Restrict account",
            "Restrict account access permanently to protect community safety.",
            "Account access has been restricted to protect community safety and well-being.",
            GroupPath.ADMINISTRATORS),
    USER_UNBANNED(
            "Restore account",
            "Lift account restriction.",
            "Account access restrictions have been lifted.",
            GroupPath.ADMINISTRATORS),
    USER_REPUTATION_ADJUSTED(
            "Adjust participation score",
            "Update member participation metric.",
            "Your community participation score was updated.",
            GroupPath.ADMINISTRATORS),
    USER_VIEW_INACTIVE(
            "View inactive users",
            "Browse inactive user accounts.",
            "Accessed inactive user accounts log.",
            GroupPath.ADMINISTRATORS),
    USER_VIEW_DELETED(
            "View deleted users",
            "Browse deleted user records.",
            "Accessed deleted user records log.",
            GroupPath.ADMINISTRATORS),
    USER_PURGE(
            "Purge user data",
            "Permanently delete user personal data.",
            "User personal data was permanently purged.",
            GroupPath.ADMINISTRATORS),
    USER_REACTIVATE(
            "Reactivate User",
            "Reactivate a dormant user account.",
            "A user account was reactivated.",
            GroupPath.ADMINISTRATORS),

    // Permission changes

    /**
     * <p>Distinct from {@link UserAuditAction#DEMOTED}: this is the
     * moderation view of the demotion, used when the demotion was triggered
     * by a moderation context (e.g., a content report resolution). Routine
     * admin demotions are logged in {@code user_audit_log} only.
     */
    USER_DEMOTED(
            "Demote user",
            "Demote a user as a consequence of a moderation review.",
            "Your community group was changed as part of a moderation review.",
            GroupPath.ADMINISTRATORS
    ),

    /**
     * <p>Distinct from {@link #USER_SUSPENDED}: suspension restricts
     * participation (the user can still log in); account disablement locks
     * the user out at the identity level. Distinguish the two carefully.
     */
    USER_ACCOUNT_DISABLED(
            "Disable user account",
            "Disable a user's account access as a consequence of a moderation review.",
            "Your account access has been disabled as part of a moderation review.",
            GroupPath.ADMINISTRATORS
    ),

    /**
     * <p>Distinct from {@link #USER_UNSUSPENDED}: unsuspension restores
     * participation; account enablement restores identity-level access.
     */
    USER_ACCOUNT_ENABLED(
            "Enable user account",
            "Restore a user's account access as a consequence of a moderation review.",
            "Your account access has been restored.",
            GroupPath.ADMINISTRATORS
    ),
    

    // Report handling
    REPORT_ASSIGNED(
            "Assign report",
            "Assign report to a specific moderator.",
            "Your report is being reviewed by a dedicated member of our moderation team.",
            GroupPath.MODERATORS),
    REPORT_ESCALATED(
            "Escalate report",
            "Refer report for specialized review.",
            "This report was referred for specialized administrator review.",
            GroupPath.MODERATORS),
    REPORT_ACTIONED(
            "Action report",
            "Resolve report with appropriate community action.",
            "Thank you for helping keep our space safe. Action was taken based on your report.",
            GroupPath.MODERATORS),
    REPORT_DISMISSED(
            "Dismiss report",
            "Conclude report with no further action required.",
            "Thank you for reaching out. After careful review, no further action was required.",
            GroupPath.MODERATORS),
    REPORT_DETAILS_UPDATED(
            "Update report details",
            "Update internal notes or metadata on a report.",
            "Report details were updated.",
            GroupPath.MODERATORS),

    // System/bulk actions
    BULK_ACTION(
            "Bulk action",
            "Execute batch action across multiple records.",
            "A batch operation was executed across selected items.",
            GroupPath.ADMINISTRATORS);

    private final String displayName;
    private final String description;
    private final String defaultNotificationMessage;
    private final GroupPath requiredGroup;


    ModerationAction(String displayName, String description, String defaultNotificationMessage, GroupPath requiredGroup) {
        this.displayName = displayName;
        this.description = description;
        this.defaultNotificationMessage = defaultNotificationMessage;
        this.requiredGroup = requiredGroup;
    }

    public EnumDetailResponse toDetail(){
        return EnumDetailResponse.builder()
                .name(this.name())
                .displayName(this.displayName)
                .description(this.description)
                .build();
    }

    public ModerationActionDetailResponse toDetailedResponse(){
        return ModerationActionDetailResponse.builder()
                .name(this.name())
                .displayName(this.displayName)
                .description(this.description)
                .defaultNotificationMessage(this.defaultNotificationMessage)
                .requiredGroup(this.requiredGroup)
                .build();
    }



    public static ModerationAction fromString(String value){
        if(value == null){
            return null;
        }
        try {
            return ModerationAction.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public boolean isAllowedFor(ViewerContext viewerContext){
        //  Superadmins bypass all group checks
        if(viewerContext.isSuperAdmin()){
            return true;
        }

        // Regular admins/moderators need to be in the required group
        return viewerContext.isInGroup(requiredGroup);
    }

    public Mono<Void> checkPermission(ViewerContext viewerContext){
        if (!isAllowedFor(viewerContext)) {  // ✅ If NOT allowed → error
            return Mono.error(new ApiException(
                    String.format("You do not have permission to %s. This action requires %s group.",
                            getDisplayName().toLowerCase(),
                            requiredGroup.getDisplayName()),
                    ErrorCode.FORBIDDEN
            ));
        }
        return Mono.empty();
    }

    /**
     * Returns the {@link UserAuditReasonKey} options valid when this moderation
     * action crosses into administrative user-audit territory.
     *
     * <p>Returns an empty set for content, thread, category, and report-only
     * actions that do not generate a {@code user_audit_log} entry.
     */
    public Set<UserAuditReasonKey> getLinkedAuditReasons() {
        return switch (this) {
            case USER_DEMOTED -> Set.of(
                    UserAuditReasonKey.POLICY_VIOLATION,
                    UserAuditReasonKey.CODE_OF_CONDUCT_VIOLATION
            );
            case USER_ACCOUNT_DISABLED -> Set.of(
                    UserAuditReasonKey.TEMP_SUSPENSION,
                    UserAuditReasonKey.SECURITY_CONCERN,
                    UserAuditReasonKey.SAFETY_CONCERN
            );
            case USER_ACCOUNT_ENABLED -> Set.of(
                    UserAuditReasonKey.SUSPENSION_LIFTED,
                    UserAuditReasonKey.ACTION_REVERSED,
                    UserAuditReasonKey.READY_TO_RETURN
            );
            default -> Set.of();
        };
    }

    /**
     * Indicates whether this moderation action requires a corresponding
     * entry in {@code user_audit_log}.
     */
    public boolean triggerUserAuditLog() {
        return !getLinkedAuditReasons().isEmpty();
    }

}
