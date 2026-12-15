package com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser.log;

/**
 * Minimal moderation-side metadata for admin-linked escalations
 * ({@code USER_DEMOTED}, {@code USER_ACCOUNT_DISABLED}, {@code USER_ACCOUNT_ENABLED}).
 * Group/enabled-state diffs and audit reason live in {@code user_audit_log} via {@code user_audit_log_id}.
 */
public record AdminEscalationMeta(
    String contextNote
) {
}
