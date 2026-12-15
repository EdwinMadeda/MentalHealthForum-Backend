package com.mentalhealthforum.mentalhealthforum_backend.dto.moderationEnhancedActionsAndWorkflows.log;

import com.mentalhealthforum.mentalhealthforum_backend.enums.WarningType;

import java.time.Instant;
import java.util.UUID;

/**
 * Point-in-time metadata for {@code ModerationAction.USER_WARNED}.
 * Keeps only event-specific snapshot fields rather than duplicating full warning state.
 */
public record UserWarnedMeta(
        UUID warningId,
        WarningType warningType,
        Instant expiresAt
) {}
