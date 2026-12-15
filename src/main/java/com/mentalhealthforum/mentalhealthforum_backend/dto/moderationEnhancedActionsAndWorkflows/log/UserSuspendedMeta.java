package com.mentalhealthforum.mentalhealthforum_backend.dto.moderationEnhancedActionsAndWorkflows.log;

import java.time.Instant;
import java.util.UUID;

/**
 * Snapshot metadata for {@code ModerationAction.USER_SUSPENDED}.
 * Captures the restriction ID and multi-day window snapshot when the suspension took effect.
 */
public record UserSuspendedMeta(
        UUID restrictionId,
        Integer durationHours,
        Instant expiresAt
) {}
