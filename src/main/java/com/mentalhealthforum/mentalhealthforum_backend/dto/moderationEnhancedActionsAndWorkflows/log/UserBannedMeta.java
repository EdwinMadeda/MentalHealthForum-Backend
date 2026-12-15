package com.mentalhealthforum.mentalhealthforum_backend.dto.moderationEnhancedActionsAndWorkflows.log;

import com.mentalhealthforum.mentalhealthforum_backend.enums.WarningType;

import java.time.Instant;
import java.util.UUID;

/**
 * Snapshot metadata for {@code ModerationAction.USER_BANNED}.
 * Captures the restriction ID and permanence/expiration snapshot when the ban was applied.
 */
public record UserBannedMeta(
        UUID restrictionId,
        boolean permanent,
        Instant expiresAt
) {}
