package com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.log;

import com.mentalhealthforum.mentalhealthforum_backend.enums.PostType;

import java.time.Instant;

/**
 * Point-in-time snapshot metadata for {@code ModerationAction.POST_PERMANENTLY_DELETED}.
 * Preserves minimal non-navigable context before the {@code forum_posts} row is deleted.
 */
public record PostPurgedMeta(
    PostType postType,
    Instant postCreatedAt,
    String contentPreview
) {}
