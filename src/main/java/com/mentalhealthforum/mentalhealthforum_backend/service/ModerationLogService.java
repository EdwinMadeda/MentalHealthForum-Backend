package com.mentalhealthforum.mentalhealthforum_backend.service;

import com.mentalhealthforum.mentalhealthforum_backend.dto.moderationEnhancedActionsAndWorkflows.log.*;
import com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.log.RecordPostContentWarningCommand;
import com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.log.RecordPostEditedCommand;
import com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.log.RecordPostPurgedCommand;
import com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.log.RecordPostStateCommand;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser.log.RecordAdminEscalationCommand;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ModerationAction;
import com.mentalhealthforum.mentalhealthforum_backend.model.ModerationLogEntity;

import reactor.core.publisher.Mono;

public interface ModerationLogService {
    Mono<ModerationLogEntity> recordUserWarned(RecordUserWarningCommand cmd);

    Mono<ModerationLogEntity> recordUserMuted(RecordUserMuteCommand cmd);

    Mono<ModerationLogEntity> recordUserUnMuted(RecordUserUnmuteCommand cmd);

    Mono<ModerationLogEntity> recordUserSuspended(RecordUserSuspendCommand cmd);

    Mono<ModerationLogEntity> recordUserUnsuspended(RecordUserUnsuspendCommand cmd);

    Mono<ModerationLogEntity> recordUserBanned(RecordUserBanCommand cmd);

    Mono<ModerationLogEntity> recordUserUnbanned(RecordUserUnbanCommand cmd);

    Mono<ModerationLogEntity> recordAdminEscalation(ModerationAction action, RecordAdminEscalationCommand cmd);

    Mono<ModerationLogEntity> recordPostEdited(RecordPostEditedCommand cmd);

    Mono<ModerationLogEntity> recordPostContentWarningAdded(RecordPostContentWarningCommand cmd);

    Mono<ModerationLogEntity> recordPostDeleted(RecordPostStateCommand cmd);

    Mono<ModerationLogEntity> recordPostRestored(RecordPostStateCommand cmd);

    Mono<ModerationLogEntity> recordPostPermanentlyDeleted(RecordPostPurgedCommand cmd);
}
