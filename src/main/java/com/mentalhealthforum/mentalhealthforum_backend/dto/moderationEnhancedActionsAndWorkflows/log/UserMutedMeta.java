package com.mentalhealthforum.mentalhealthforum_backend.dto.moderationEnhancedActionsAndWorkflows.log;

import java.time.Instant;
import java.util.UUID;

/**
 * Snapshot metadata for {@code ModerationAction.USER_MUTED}.
 * Captures the restriction ID and time-window snapshot at the moment the mute took effect.
 */
public record UserMutedMeta(
        UUID restrictionId,
        Integer durationHours,
        Instant expiresAt
) {}
