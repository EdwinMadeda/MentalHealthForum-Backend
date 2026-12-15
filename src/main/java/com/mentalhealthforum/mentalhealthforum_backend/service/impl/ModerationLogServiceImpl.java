package com.mentalhealthforum.mentalhealthforum_backend.service.impl;

import com.mentalhealthforum.mentalhealthforum_backend.dto.moderationEnhancedActionsAndWorkflows.log.*;
import com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.log.RecordPostContentWarningCommand;
import com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.log.RecordPostEditedCommand;
import com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.log.RecordPostPurgedCommand;
import com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.log.RecordPostStateCommand;
import com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.log.RecordThreadMergedCommand;
import com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.log.RecordThreadMovedCommand;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser.log.RecordAdminEscalationCommand;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ModerationAction;
import com.mentalhealthforum.mentalhealthforum_backend.model.ModerationLogEntity;
import com.mentalhealthforum.mentalhealthforum_backend.repository.ModerationLogRepository;

import com.mentalhealthforum.mentalhealthforum_backend.service.ModerationLogService;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.Instant;

@Service
public class ModerationLogServiceImpl implements ModerationLogService {

    private final ModerationLogRepository moderationLogRepository;

    public ModerationLogServiceImpl(ModerationLogRepository moderationLogRepository) {
        this.moderationLogRepository = moderationLogRepository;
    }


    @Override
    public Mono<ModerationLogEntity> recordUserWarned(RecordUserWarningCommand cmd){
        ModerationLogEntity entity = ModerationLogEntity.builder()
                .action(ModerationAction.USER_WARNED)
                .performedBy(cmd.performedBy())
                .performedAt(Instant.now())
                .targetUserId(cmd.targetUserId())
                .targetPostId(cmd.targetPostId())
                .targetThreadId(cmd.targetThreadId())
                .reportId(cmd.reportId())
                .build();

        entity.setMetadataFromObject(cmd.metadata());
        return moderationLogRepository.save(entity);
    }

    @Override
    public Mono<ModerationLogEntity> recordUserMuted(RecordUserMuteCommand cmd){
        ModerationLogEntity entity = ModerationLogEntity.builder()
                .action(ModerationAction.USER_MUTED)
                .performedBy(cmd.performedBy())
                .performedAt(Instant.now())
                .targetUserId(cmd.targetUserId())
                .reportId(cmd.reportId())
                .build();

        entity.setMetadataFromObject(cmd.metadata());
        return moderationLogRepository.save(entity);
    }

    @Override
    public Mono<ModerationLogEntity> recordUserUnMuted(RecordUserUnmuteCommand cmd){
        ModerationLogEntity entity = ModerationLogEntity.builder()
                .action(ModerationAction.USER_UNMUTED)
                .performedBy(cmd.performedBy())
                .performedAt(Instant.now())
                .targetUserId(cmd.targetUserId())
                .reportId(cmd.reportId())
                .build();

        entity.setMetadataFromObject(cmd.metadata());
        return moderationLogRepository.save(entity);
    }

    @Override
    public Mono<ModerationLogEntity> recordUserSuspended(RecordUserSuspendCommand cmd){
        ModerationLogEntity entity = ModerationLogEntity.builder()
                .action(ModerationAction.USER_SUSPENDED)
                .performedBy(cmd.performedBy())
                .performedAt(Instant.now())
                .targetUserId(cmd.targetUserId())
                .reportId(cmd.reportId())
                .build();

        entity.setMetadataFromObject(cmd.metadata());
        return moderationLogRepository.save(entity);
    }

    @Override
    public Mono<ModerationLogEntity> recordUserUnsuspended(RecordUserUnsuspendCommand cmd){
        ModerationLogEntity entity = ModerationLogEntity.builder()
                .action(ModerationAction.USER_UNSUSPENDED)
                .performedBy(cmd.performedBy())
                .performedAt(Instant.now())
                .targetUserId(cmd.targetUserId())
                .targetPostId(cmd.targetPostId())
                .targetThreadId(cmd.targetThreadId())
                .reportId(cmd.reportId())
                .build();

        entity.setMetadataFromObject(cmd.metadata());
        return moderationLogRepository.save(entity);
    }


    @Override
    public Mono<ModerationLogEntity> recordUserBanned(RecordUserBanCommand cmd){
        ModerationLogEntity entity = ModerationLogEntity.builder()
                .action(ModerationAction.USER_BANNED)
                .performedBy(cmd.performedBy())
                .performedAt(Instant.now())
                .targetUserId(cmd.targetUserId())
                .reportId(cmd.reportId())
                .build();

        entity.setMetadataFromObject(cmd.metadata());
        return moderationLogRepository.save(entity);
    }

    @Override
    public Mono<ModerationLogEntity> recordUserUnbanned(RecordUserUnbanCommand cmd){
        ModerationLogEntity entity = ModerationLogEntity.builder()
                .action(ModerationAction.USER_UNBANNED)
                .performedBy(cmd.performedBy())
                .performedAt(Instant.now())
                .targetUserId(cmd.targetUserId())
                .targetPostId(cmd.targetPostId())
                .targetThreadId(cmd.targetThreadId())
                .reportId(cmd.reportId())
                .build();

        entity.setMetadataFromObject(cmd.metadata());
        return moderationLogRepository.save(entity);
    }

    @Override
    public Mono<ModerationLogEntity> recordAdminEscalation(ModerationAction action, RecordAdminEscalationCommand cmd){
        ModerationLogEntity entity = ModerationLogEntity.builder()
                .action(action)
                .performedBy(cmd.performedBy())
                .performedAt(Instant.now())
                .targetUserId(cmd.targetUserId())
                .reportId(cmd.reportId())
                .build();

        entity.setMetadataFromObject(cmd.metadata());
        return moderationLogRepository.save(entity);
    }

    @Override
    public Mono<ModerationLogEntity> recordPostEdited(RecordPostEditedCommand cmd){
        ModerationLogEntity entity = ModerationLogEntity.builder()
                .action(ModerationAction.POST_EDITED)
                .performedBy(cmd.performedBy())
                .performedAt(Instant.now())
                .targetPostId(cmd.targetPostId())
                .targetThreadId(cmd.targetThreadId())
                .targetUserId(cmd.targetUserId())
                .reportId(cmd.reportId())
                .build();

        entity.setMetadataFromObject(cmd.metadata());
        return moderationLogRepository.save(entity);
    }

    @Override
    public Mono<ModerationLogEntity> recordPostContentWarningAdded(RecordPostContentWarningCommand cmd){
        ModerationLogEntity entity = ModerationLogEntity.builder()
                .action(ModerationAction.POST_CONTENT_WARNING_ADDED)
                .performedBy(cmd.performedBy())
                .performedAt(Instant.now())
                .targetPostId(cmd.targetPostId())
                .targetThreadId(cmd.targetThreadId())
                .targetUserId(cmd.targetUserId())
                .reportId(cmd.reportId())
                .build();

        entity.setMetadataFromObject(cmd.metadata());
        return moderationLogRepository.save(entity);
    }

    @Override
    public Mono<ModerationLogEntity> recordPostDeleted(RecordPostStateCommand cmd){
        ModerationLogEntity entity = ModerationLogEntity.builder()
                .action(ModerationAction.POST_DELETED)
                .performedBy(cmd.performedBy())
                .performedAt(Instant.now())
                .targetPostId(cmd.targetPostId())
                .targetThreadId(cmd.targetThreadId())
                .targetUserId(cmd.targetUserId())
                .reportId(cmd.reportId())
                .build();

        return moderationLogRepository.save(entity);
    }

    @Override
    public Mono<ModerationLogEntity> recordPostRestored(RecordPostStateCommand cmd){
        ModerationLogEntity entity = ModerationLogEntity.builder()
                .action(ModerationAction.POST_RESTORED)
                .performedBy(cmd.performedBy())
                .performedAt(Instant.now())
                .targetPostId(cmd.targetPostId())
                .targetThreadId(cmd.targetThreadId())
                .targetUserId(cmd.targetUserId())
                .reportId(cmd.reportId())
                .build();

        return moderationLogRepository.save(entity);
    }

    @Override
    public Mono<ModerationLogEntity> recordPostPermanentlyDeleted(RecordPostPurgedCommand cmd){
        ModerationLogEntity entity = ModerationLogEntity.builder()
                .action(ModerationAction.POST_PERMANENTLY_DELETED)
                .performedBy(cmd.performedBy())
                .performedAt(Instant.now())
                .targetPostId(cmd.targetPostId())
                .targetThreadId(cmd.targetThreadId())
                .targetUserId(cmd.targetUserId())
                .reportId(cmd.reportId())
                .build();

        entity.setMetadataFromObject(cmd.metadata());
        return moderationLogRepository.save(entity);
    }


    public Mono<ModerationLogEntity> recordThreadMoved(RecordThreadMovedCommand cmd){
        ModerationLogEntity entity = ModerationLogEntity.builder()
                .action(ModerationAction.THREAD_MOVED)
                .performedBy(cmd.performedBy())
                .performedAt(Instant.now())
                .targetThreadId(cmd.targetThreadId())
                .targetUserId(cmd.targetUserId())
                .reportId(cmd.reportId())
                .build();

        entity.setMetadataFromObject(cmd.metadata());
        return moderationLogRepository.save(entity);
    }

    public Mono<ModerationLogEntity> recordThreadMerged(RecordThreadMergedCommand cmd){
        ModerationLogEntity entity = ModerationLogEntity.builder()
                .action(ModerationAction.THREAD_MERGED)
                .performedBy(cmd.performedBy())
                .performedAt(Instant.now())
                .targetThreadId(cmd.targetThreadId())
                .targetUserId(cmd.targetUserId())
                .reportId(cmd.reportId())
                .build();

        entity.setMetadataFromObject(cmd.metadata());
        return moderationLogRepository.save(entity);
    }

    public Mono<ModerationLogEntity> recordThreadSplitMerged(RecordThreadMergedCommand cmd){
        ModerationLogEntity entity = ModerationLogEntity.builder()
                .action(ModerationAction.THREAD_SPLIT)
                .performedBy(cmd.performedBy())
                .performedAt(Instant.now())
                .targetThreadId(cmd.targetThreadId())
                .targetUserId(cmd.targetUserId())
                .reportId(cmd.reportId())
                .build();

        entity.setMetadataFromObject(cmd.metadata());
        return moderationLogRepository.save(entity);
    }

    public Mono<ModerationLogEntity> recordThreadThreadChanged(RecordThreadMergedCommand cmd){
        ModerationLogEntity entity = ModerationLogEntity.builder()
                .action(ModerationAction.THREAD_TYPE_CHANGED)
                .performedBy(cmd.performedBy())
                .performedAt(Instant.now())
                .targetThreadId(cmd.targetThreadId())
                .targetUserId(cmd.targetUserId())
                .reportId(cmd.reportId())
                .build();

        entity.setMetadataFromObject(cmd.metadata());
        return moderationLogRepository.save(entity);
    }

}
