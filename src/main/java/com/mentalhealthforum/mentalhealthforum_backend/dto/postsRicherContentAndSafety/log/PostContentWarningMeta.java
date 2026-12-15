package com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.log;

import com.mentalhealthforum.mentalhealthforum_backend.enums.ContentWarningType;

/**
 * Snapshot metadata for {@code ModerationAction.POST_CONTENT_WARNING_ADDED}.
 * Captures the content warning applied to the post at moderation time.
 */
public record PostContentWarningMeta(
        ContentWarningType contentWarningType,
        String ContentWarningCustomText
) {}
