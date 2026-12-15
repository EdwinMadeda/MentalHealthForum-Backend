package com.mentalhealthforum.mentalhealthforum_backend.dto.moderationEnhancedActionsAndWorkflows.log;

import java.time.Instant;
import java.util.UUID;

/**
 * Transition metadata for {@code ModerationAction.USER_UNSUSPENDED}.
 * Captures the lifted restriction reference and transition snapshot.
 */
public record UserUnsuspendedMeta(
        UUID restrictionId,
        Instant liftedAt,
        boolean earlyLift
) {}
