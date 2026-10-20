package com.mentalhealthforum.mentalhealthforum_backend.service.impl;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.PaginatedResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.ViewerContext;
import com.mentalhealthforum.mentalhealthforum_backend.dto.discovery.BookmarkCountRecord;
import com.mentalhealthforum.mentalhealthforum_backend.dto.discovery.BookmarkStatusRecord;
import com.mentalhealthforum.mentalhealthforum_backend.dto.discovery.WatchStatusRecord;
import com.mentalhealthforum.mentalhealthforum_backend.dto.forumCategoriesHierarchicalAndTagged.*;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.FilterMetadata;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.FilterOption;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.SortOption;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.ThreadFilterDto;
import com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.AddContentWarningRequest;
import com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.PostDetails;
import com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.PostProjection;
import com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.*;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.UserProjection;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserDetails;
import com.mentalhealthforum.mentalhealthforum_backend.enums.*;
import com.mentalhealthforum.mentalhealthforum_backend.enums.listings.ThreadSortField;
import com.mentalhealthforum.mentalhealthforum_backend.exception.error.ApiException;
import com.mentalhealthforum.mentalhealthforum_backend.exception.error.InvalidPaginationException;
import com.mentalhealthforum.mentalhealthforum_backend.model.*;
import com.mentalhealthforum.mentalhealthforum_backend.repository.*;
import com.mentalhealthforum.mentalhealthforum_backend.service.*;
import com.mentalhealthforum.mentalhealthforum_backend.utils.NormalizeUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class ThreadServiceImpl implements ThreadService {

    private static final Logger log = LoggerFactory.getLogger(ThreadServiceImpl.class);

    private final TransactionalOperator transactionalOperator;
    private final AppUserRepository appUserRepository;
    private final CategoryRepository categoryRepository;
    private final CategoryTagRepository categoryTagRepository;
    private final ThreadRepository threadRepository;
    private final ThreadEditHistoryRepository threadEditHistoryRepository;
    private final PostRepository postRepository;
    private final ThreadTypeDefinitionRepository threadTypeDefinitionRepository;
    private final ThreadStatusDefinitionRepository threadStatusDefinitionRepository;
    private final ThreadBookmarkRepository threadBookmarkRepository;
    private final WatchThreadRepository watchThreadRepository;
    private final BookmarkService bookmarkService;
    private final UserModerationService userModerationService;
    private final WatchThreadService watchThreadService;


    public ThreadServiceImpl(
            TransactionalOperator transactionalOperator,
            AppUserRepository appUserRepository,
            CategoryRepository categoryRepository,
            CategoryTagRepository categoryTagRepository,
            ThreadRepository threadRepository,
            ThreadEditHistoryRepository threadEditHistoryRepository,
            PostRepository postRepository,
            ThreadTypeDefinitionRepository threadTypeDefinitionRepository,
            ThreadStatusDefinitionRepository threadStatusDefinitionRepository,
            ThreadBookmarkRepository threadBookmarkRepository,
            WatchThreadRepository watchThreadRepository,
            CategoryTagService categoryTagService,
            BookmarkService bookmarkService,
            UserModerationService userModerationService,
            WatchThreadService watchThreadService) {
        this.transactionalOperator = transactionalOperator;
        this.appUserRepository = appUserRepository;
        this.categoryRepository = categoryRepository;
        this.categoryTagRepository = categoryTagRepository;
        this.threadRepository = threadRepository;
        this.threadEditHistoryRepository = threadEditHistoryRepository;
        this.postRepository = postRepository;
        this.threadTypeDefinitionRepository = threadTypeDefinitionRepository;
        this.threadStatusDefinitionRepository = threadStatusDefinitionRepository;
        this.threadBookmarkRepository = threadBookmarkRepository;
        this.watchThreadRepository = watchThreadRepository;
        this.bookmarkService = bookmarkService;
        this.userModerationService = userModerationService;

        this.watchThreadService = watchThreadService;
    }

    // ==================== USER ACTIONS ====================

    @Override
    public Mono<ThreadResponse> createThread(CreateThreadRequest request, ViewerContext viewerContext) {
        String userId = viewerContext.getUserId();
        List<String> normalizedTags = NormalizeUtils.normalizeTags(request.getTags());


        return appUserRepository.findAppUserByKeycloakId(userId)
                .switchIfEmpty(Mono.error(new ApiException("User not found", ErrorCode.RESOURCE_NOT_FOUND)))
                .flatMap(appUser -> userModerationService.requireNotMuted(appUser.getKeycloakId(), "create threads")
                        .then(validateCategoryVisible(request.getCategoryId(), viewerContext)))
                .flatMap(category -> createAndSaveThread(request, userId, normalizedTags))
                .flatMap(thread -> enrichSingleThreadWithData(thread, viewerContext))
                .as(transactionalOperator::transactional);
    }


    @Override
    public Mono<ThreadResponse> getThread(UUID threadId, ViewerContext viewerContext) {
        return findThread(threadId, viewerContext)
                .flatMap(thread -> threadRepository.incrementViewCount(threadId)
                        .then(enrichSingleThreadWithData(thread, viewerContext)));

    }

    // ==================== THREAD LISTINGS WITH PAGINATION ====================

    @Override
    public Mono<PaginatedResponse<ThreadResponse>> getAllThreads(
            int page,
            int size,
            UUID categoryId,
            UUID creatorId,
            ThreadType threadType,
            ThreadStatus threadStatus,
            Boolean isDeleted,
            Boolean isFeatured,
            Boolean hasContentWarning,
            Boolean isBookmarked,
            Boolean isWatched,
            UUID categoryTagId,
            String search,
            ThreadSortField sortBy,
            String sortDirection,
            ViewerContext viewerContext
    ) {

        UUID viewerId = UUID.fromString(viewerContext.getUserId());

        if ((isDeleted != null && isDeleted)) {
            boolean canViewAllDeleted = ModerationAction.VIEW_DELETED_THREADS.isAllowedFor(viewerContext);
            // Silent: force filter to current user without error
            if (!canViewAllDeleted) {
                creatorId = viewerId;
            }
        }

        if (page < 0 || size <= 0) {
            log.error("Invalid pagination parameters: page={}, size={}", page, size);
            throw new InvalidPaginationException();
        }

        int offset = page * size;

        String effectiveThreadType = threadType != null ? threadType.name() : null;
        String effectiveThreadStatus = threadStatus != null ? threadStatus.name() : null;
        String effectiveSearch = (search == null || search.trim().isEmpty()) ? null : search.trim();

        ThreadSortField sortByField = sortBy != null ? sortBy : ThreadSortField.DEFAULT;
        String normalizedSortDirection = sortByField.determineSortDirection(sortDirection);

        Flux<ThreadEntity> theadsFlux = threadRepository.findAllPaginated(
                viewerId,
                categoryId, creatorId,
                effectiveThreadType, effectiveThreadStatus,
                isDeleted, isFeatured, hasContentWarning,
                isBookmarked, isWatched,
                categoryTagId,
                effectiveSearch,
                sortByField.getValue(), normalizedSortDirection, size, offset);

        Mono<Long> totalCount = threadRepository.countAllPaginated(
                viewerId,
                categoryId, creatorId,
                effectiveThreadType, effectiveThreadStatus,
                isDeleted, isFeatured, hasContentWarning,
                isBookmarked, isWatched,
                categoryTagId,
                effectiveSearch);

        return Mono.zip(
                theadsFlux.collectList(),
                totalCount
        ).flatMap(tuple -> {
            List<ThreadEntity> threads = tuple.getT1();
            long total = tuple.getT2();

            if (threads.isEmpty()) {
                FilterMetadata<Object> filters = FilterMetadata.builder()
                        .sortOptions(getThreadSortOptions())
                        .build();
                return Mono.just(new PaginatedResponse<>(List.of(), page, size, total, filters));
            }

            return enrichThreadWithBatchData(threads, viewerId, viewerContext)
                    .map( enrichedThreadData-> {

                        FilterMetadata<ThreadFilterDto> filters = buildThreadFilters(enrichedThreadData);
                        return new PaginatedResponse<>(enrichedThreadData.responses, page, size, total, filters);
                    });
        });

    }

    @Override
    public Mono<ThreadResponse> updateOwnThread(UUID threadId, UpdateOwnThreadRequest request, ViewerContext viewerContext) {
        UUID creatorId = UUID.fromString(viewerContext.getUserId());
        return performUserAction(
                threadId,
                viewerContext,
                "update thread",
                thread -> {
                    boolean updated = false;

                    // Save edit history BEFORE changes
                    ThreadEditHistoryEntity history = ThreadEditHistoryEntity.builder()
                            .threadId(threadId)
                            .previousTitle(thread.getTitle())
                            .previousTags(thread.getTags())
                            .previousContentWarningType(thread.getContentWarningType())
                            .previousContentWarningCustomText(thread.getContentWarningCustomText())
                            .editedBy(creatorId)
                            .editReasonType(request.getEditReason())
                            .editReasonCustomText(request.getEditReasonCustomText())
                            .isModeratorEdit(false)
                            .build();

                    // Apply updates
                    if (request.getTitle() != null && !request.getTitle().equals(thread.getTitle())) {
                        thread.setTitle(request.getTitle());
                        updated = true;
                    }

                    if (request.getContentWarningType() != null && !request.getContentWarningType().equals(thread.getContentWarningType())) {
                        thread.setContentWarningType(request.getContentWarningType());
                        updated = true;
                    }

                    if (request.getContentWarningCustomText() != null && !request.getContentWarningCustomText().equals(thread.getContentWarningCustomText())) {
                        thread.setContentWarningCustomText(request.getContentWarningCustomText());
                        updated = true;
                    }

                    if (request.getTags() != null && !request.getTags().equals(thread.getTags())) {
                        List<String> normalizedTags = NormalizeUtils.normalizeTags(request.getTags());
                        thread.setTags(normalizedTags);
                        updated = true;
                    }

                    if (updated) {
                        thread.setUpdatedAt(Instant.now());
                        return threadEditHistoryRepository.save(history)
                                .then(threadRepository.save(thread))
                                .flatMap(t -> enrichSingleThreadWithData(thread, viewerContext));
                    }
                    return Mono.just(thread).flatMap(t -> enrichSingleThreadWithData(thread, viewerContext));
                },
                null,
                null
        );
    }

    @Override
    public Mono<Void> softDeleteOwnThread(UUID threadId, ViewerContext viewerContext) {
        return performUserAction(
                threadId,
                viewerContext,
                "soft delete thread",
                thread -> {
                    return threadRepository.softDeleteThread(threadId);
                },
                null,
                null
        );
    }

    @Override
    public Mono<Void> setBestAnswerAsOriginalPoster(UUID threadId, UUID postId, ViewerContext viewerContext) {
        return performUserAction(
                threadId,
                viewerContext,
                "set best answer",
                thread -> {
                    return threadRepository.setBestAnswer(postId, threadId, UUID.fromString(viewerContext.getUserId()));
                },
                thread -> thread.getThreadType() == ThreadType.QUESTION,
                "Only QUESTION threads can have a best answer"
        );
    }

    // ==================== MODERATOR ACTIONS ====================

    @Override
    public Mono<ThreadResponse> archiveThread(UUID threadId, ViewerContext viewerContext) {

        return ModerationAction.THREAD_ARCHIVED.checkPermission(viewerContext)
                .then(performModeratorAction(threadId, viewerContext,
                        thread -> {
                            return threadRepository.updateThreadStatus(threadId, ThreadStatus.ARCHIVED.name())
                                    .then(threadRepository.clearLockMetadata(threadId))
                                    .then(findThread(threadId, viewerContext))
                                    .flatMap(t -> enrichSingleThreadWithData(thread, viewerContext));
                        },
                        List.of(
                                new ValidationRule(
                                        thread -> thread.getThreadStatus() == ThreadStatus.ARCHIVED,
                                        "Thread already archived",
                                        ErrorCode.VALIDATION_FAILED
                                )
                        ),
                        true
                ));
    }

    @Override
    public Mono<ThreadResponse> unArchiveThread(UUID threadId, ViewerContext viewerContext) {

        return ModerationAction.THREAD_UNARCHIVED.checkPermission(viewerContext)
                .then(performModeratorAction(threadId, viewerContext,
                        thread -> {
                            return threadRepository.updateThreadStatus(threadId, ThreadStatus.OPEN.name())
                                    .then(threadRepository.clearLockMetadata(threadId))
                                    .then(findThread(threadId, viewerContext))
                                    .flatMap(t -> enrichSingleThreadWithData(thread, viewerContext));
                        },
                        List.of(
                                new ValidationRule(
                                        thread -> thread.getThreadStatus() != ThreadStatus.ARCHIVED,
                                        "Thread is not archived",
                                        ErrorCode.VALIDATION_FAILED
                                )
                        ),
                        true
                ));
    }

    @Override
    public Mono<ThreadResponse> lockThread(UUID threadId, LockThreadRequest request, ViewerContext viewerContext) {
        UUID moderatorId = UUID.fromString(viewerContext.getUserId());
        return ModerationAction.THREAD_LOCKED.checkPermission(viewerContext)
                .then(performModeratorAction(threadId, viewerContext,
                        thread -> {
                            Instant lockExpiry = request.durationHours() != null
                                    ? Instant.now().plus(request.durationHours(), ChronoUnit.HOURS)
                                    : null;

                            return threadRepository.updateThreadStatus(threadId, ThreadStatus.CLOSED.name())
                                    .then(threadRepository.updateLockReason(threadId, request.reason(), moderatorId))
                                    .then(threadRepository.updateLockExpiry(threadId, lockExpiry))
                                    .then(findThread(threadId, viewerContext))
                                    .flatMap(t -> enrichSingleThreadWithData(thread, viewerContext));

                        },
                        List.of(
                                new ValidationRule(
                                        thread -> thread.getThreadStatus() == ThreadStatus.CLOSED,
                                        "Thread is already locked",
                                        ErrorCode.VALIDATION_FAILED
                                )
                        ),
                        true
                ));
    }

    @Override
    public Mono<ThreadResponse> unlockThread(UUID threadId, ViewerContext viewerContext) {
        return ModerationAction.THREAD_UNLOCKED.checkPermission(viewerContext)
                .then(performModeratorAction(threadId, viewerContext,
                        thread -> {
                            return threadRepository.updateThreadStatus(threadId, ThreadStatus.OPEN.name())
                                    .then(threadRepository.clearLockMetadata(threadId))
                                    .then(findThread(threadId, viewerContext))
                                    .flatMap(t -> enrichSingleThreadWithData(thread, viewerContext));
                        },
                        List.of(
                                new ValidationRule(
                                        thread -> thread.getThreadStatus() != ThreadStatus.CLOSED,
                                        "Thread is not locked",
                                        ErrorCode.VALIDATION_FAILED
                                )
                        ),
                        true
                ));
    }

    @Override
    public Mono<ThreadResponse> updateThreadType(UUID threadId, UpdateThreadTypeRequest request, ViewerContext viewerContext) {
        ThreadType newThreadType = request.threadType();

        return ModerationAction.THREAD_TYPE_CHANGED.checkPermission(viewerContext)
                .then(performModeratorAction(threadId, viewerContext,
                        thread -> {
                            ThreadType oldThreadType = thread.getThreadType();

                            // If changing from QUESTION to something else, clear resolution data
                            if (oldThreadType == ThreadType.QUESTION && newThreadType != ThreadType.QUESTION) {
                                thread.setBestAnswerPostId(null);
                                thread.setResolvedAt(null);
                                thread.setResolvedByUserId(null);

                                // Also change status from RESOLVED to OPEN if needed
                                if (thread.getThreadStatus() == ThreadStatus.RESOLVED) {
                                    thread.setThreadStatus(ThreadStatus.OPEN);
                                }
                            }

                            // If changing TO QUESTION, no special action needed initially
                            // (status remains whatever it was, no best answer yet)

                            thread.setThreadType(newThreadType);
                            thread.setUpdatedAt(Instant.now());
                            return threadRepository.save(thread).flatMap(t -> enrichSingleThreadWithData(thread, viewerContext));
                        },
                        List.of(
                                new ValidationRule(
                                        thread -> thread.getThreadType() == newThreadType,
                                        "Thread already has this type",
                                        ErrorCode.VALIDATION_FAILED
                                )
                        ),
                        true
                ));
    }

    @Override
    public Mono<ThreadResponse> toggleSticky(UUID threadId, boolean sticky, ViewerContext viewerContext) {
        return ModerationAction.THREAD_STICKY_TOGGLED.checkPermission(viewerContext)
                .then(performModeratorAction(threadId, viewerContext,
                        thread -> {
                            return threadRepository.updateStickyStatus(threadId, sticky)
                                    .then(findThread(threadId, viewerContext))
                                    .flatMap(t -> enrichSingleThreadWithData(thread, viewerContext));
                        },
                        List.of(
                                new ValidationRule(
                                        thread -> thread.getIsSticky() == sticky,
                                        sticky ? "Thread is already sticky" : "Thread is not sticky",
                                        ErrorCode.VALIDATION_FAILED
                                )
                        ),
                        true
                ));
    }

    @Override
    public Mono<ThreadResponse> toggleFeatured(UUID threadId, boolean featured, ViewerContext viewerContext) {
        ModerationAction moderationAction = featured ? ModerationAction.THREAD_FEATURED : ModerationAction.THREAD_UNFEATURED;

        return moderationAction.checkPermission(viewerContext)
                .then(performModeratorAction(threadId, viewerContext,
                        thread -> {
                            return threadRepository.updateFeaturedStatus(threadId, featured)
                                    .then(findThread(threadId, viewerContext))
                                    .flatMap(t -> enrichSingleThreadWithData(thread, viewerContext));
                        },
                        List.of(
                                new ValidationRule(
                                        thread -> thread.getIsFeatured() == featured,
                                        featured ? "Thread is already featured" : "Thread is not featured",
                                        ErrorCode.VALIDATION_FAILED
                                )
                        ),
                        true
                ));
    }

    @Override
    public Mono<ThreadResponse> moveThread(UUID threadId, UUID newCategoryId, ViewerContext viewerContext) {
        return ModerationAction.THREAD_MOVED.checkPermission(viewerContext)
                .then(validateCategoryExists(newCategoryId))
                .then(performModeratorAction(threadId, viewerContext,
                        thread -> {
                            return threadRepository.moveThread(threadId, newCategoryId)
                                    .then(findThread(threadId, viewerContext))
                                    .flatMap(t -> enrichSingleThreadWithData(thread, viewerContext));
                        },
                        List.of(
                                new ValidationRule(
                                        thread -> thread.getCategoryId().equals(newCategoryId),
                                        "Thread is already in this category",
                                        ErrorCode.VALIDATION_FAILED
                                )
                        ),
                        true
                ));
    }

    @Override
    public Mono<Void> softDeleteThread(UUID threadId, ViewerContext viewerContext) {
        return ModerationAction.THREAD_SOFT_DELETED.checkPermission(viewerContext)
                .then(performModeratorAction(threadId, viewerContext,
                        thread -> {
                            return threadRepository.softDeleteThread(threadId);
                        },
                        List.of(
                                new ValidationRule(
                                        ThreadEntity::getIsDeleted,
                                        "Thread is already deleted",
                                        ErrorCode.VALIDATION_FAILED
                                )
                        ),
                        true
                ));
    }

    @Override
    public Mono<Void> restoreThread(UUID threadId, ViewerContext viewerContext) {
        return ModerationAction.THREAD_RESTORED.checkPermission(viewerContext)
                .then(performModeratorAction(threadId, viewerContext,
                        thread -> threadRepository.restoreThread(threadId),
                        List.of(
                                new ValidationRule(
                                        thread -> !thread.getIsDeleted(),
                                        "Thread is not soft deleted",
                                        ErrorCode.VALIDATION_FAILED
                                )
                        ),
                        false
                ));
    }

    @Override
    public Mono<ThreadResponse> setBestAnswer(UUID threadId, UUID postId, ViewerContext viewerContext) {
        UUID moderatorId = UUID.fromString(viewerContext.getUserId());
        return ModerationAction.THREAD_BEST_ANSWER_SET.checkPermission(viewerContext)
                .then(performModeratorAction(threadId, viewerContext,
                        thread -> {
                            // Though I think in future it might be best to get resolved at from somewhere else
                            return threadRepository.setBestAnswer(postId, threadId, moderatorId)
                                    .then(findThread(threadId, viewerContext))
                                    .flatMap(t -> enrichSingleThreadWithData(thread, viewerContext));
                        },
                        List.of(
                                new ValidationRule(
                                        thread -> thread.getThreadType() != ThreadType.QUESTION,
                                        "Only QUESTION threads can have a best answer",
                                        ErrorCode.VALIDATION_FAILED
                                ),
                                new ValidationRule(
                                        thread -> thread.getBestAnswerPostId() != null,
                                        "Thread already has a best answer. Clear it first",
                                        ErrorCode.VALIDATION_FAILED
                                )
                        ),
                        true
                ));
    }

    @Override
    public Mono<ThreadResponse> clearBestAnswer(UUID threadId, ViewerContext viewerContext) {
        return ModerationAction.THREAD_BEST_ANSWER_CLEARED.checkPermission(viewerContext)
                .then(performModeratorAction(threadId, viewerContext,
                        thread -> {
                            return threadRepository.clearBestAnswer(threadId)
                                    .then(findThread(threadId, viewerContext))
                                    .flatMap(t -> enrichSingleThreadWithData(thread, viewerContext));
                        },
                        List.of(
                                new ValidationRule(
                                        thread -> thread.getThreadType() != ThreadType.QUESTION,
                                        "Only QUESTION threads can have a best answer",
                                        ErrorCode.VALIDATION_FAILED
                                ),
                                new ValidationRule(
                                        thread -> thread.getBestAnswerPostId() == null,
                                        "Thread does not have a best answer to clear",
                                        ErrorCode.VALIDATION_FAILED
                                )
                        ),
                        true
                ));
    }

    @Override
    public Mono<ThreadResponse> addThreadContentWarning(UUID threadId, AddContentWarningRequest request, ViewerContext viewerContext) {
        UUID moderatorId = UUID.fromString(viewerContext.getUserId());

        return ModerationAction.THREAD_CONTENT_WARNING_ADDED.checkPermission(viewerContext)
                .then(performModeratorAction(threadId, viewerContext,
                        thread -> {

                            // Save edit history BEFORE changes
                            ThreadEditHistoryEntity history = ThreadEditHistoryEntity.builder()
                                    .threadId(threadId)
                                    .previousTitle(thread.getTitle())
                                    .previousTags(thread.getTags())
                                    .previousContentWarningType(thread.getContentWarningType())
                                    .previousContentWarningCustomText(thread.getContentWarningCustomText())
                                    .editedBy(moderatorId)
                                    .editReasonType(EditReason.CONTENT_WARNING_ADDED)
                                    .isModeratorEdit(true)
                                    .build();

                            // Apply updates
                            thread.setContentWarningType(request.contentWarningType());
                            thread.setContentWarningCustomText(request.contentWarningCustomText());
                            thread.setUpdatedAt(Instant.now());
                            return threadEditHistoryRepository.save(history)
                                    .then(threadRepository.save(thread))
                                    .flatMap(t -> enrichSingleThreadWithData(thread, viewerContext));
                        },
                        List.of(
                                new ValidationRule(
                                        thread -> thread.getContentWarningType() == request.contentWarningType() &&
                                                Objects.equals(thread.getContentWarningCustomText(), request.contentWarningCustomText()),
                                        "Thread already has this content warning",
                                        ErrorCode.VALIDATION_FAILED
                                )
                        ),
                        true
                ));
    }

    @Override
    public Mono<ThreadResponse> mergeThreads(MergeThreadRequest request, ViewerContext viewerContext) {
        UUID sourceThreadId = request.sourceThreadId();
        UUID destinationThreadId = request.destinationThreadId();
        return ModerationAction.THREAD_MERGED.checkPermission(viewerContext)
                .then(validateThreadsExist(sourceThreadId, destinationThreadId))
                .then(validateThreadsNotIdentical(sourceThreadId, destinationThreadId))
                .then(validateThreadsNotDeleted(sourceThreadId, destinationThreadId))
                .then(Mono.zip(
                        findThread(sourceThreadId, viewerContext),
                        findThread(destinationThreadId, viewerContext)))
                .flatMap(tuple -> {

                    ThreadEntity sourceThread = tuple.getT1();
                    ThreadEntity destinationThread = tuple.getT2();

                    int sourcePostCount = sourceThread.getPostCount();

                    return postRepository.moveAllPostsToThread(sourceThreadId, destinationThreadId)
                            .then(threadRepository.incrementPostCount(destinationThreadId, sourcePostCount))
                            .then(threadRepository.updateLastActivity(destinationThreadId))
                            .then(threadRepository.softDeleteThread(sourceThreadId))
                            .then(enrichSingleThreadWithData(destinationThread, viewerContext));
                })
                .as(transactionalOperator::transactional);
    }

    @Override
    public Mono<ThreadResponse> splitThread(UUID sourceThreadId, SplitThreadRequest request, ViewerContext viewerContext) {
        return ModerationAction.THREAD_SPLIT.checkPermission(viewerContext)
                .then(validatePostsExist(request.postIds()))
                .then(validatePostsBelongToThread(request.postIds(), sourceThreadId))
                .then(performModeratorAction(sourceThreadId, viewerContext,
                        sourceThread -> {
                            // Create new thread
                            ThreadEntity newThread = ThreadEntity.builder()
                                    .title(request.newThreadTitle())
                                    .creatorId(sourceThread.getCreatorId())
                                    .categoryId(sourceThread.getCategoryId())
                                    .threadType(sourceThread.getThreadType())
                                    .threadStatus(ThreadStatus.OPEN)
                                    .viewCount(0)
                                    .lastActivityAt(Instant.now())
                                    .build();

                            return threadRepository.save(newThread)
                                    .flatMap(savedThread ->
                                            // Move posts to new thread
                                            postRepository.movePostsToThread(request.postIds(), savedThread.getId())
                                                    .then(threadRepository.recalculatePostCount(savedThread.getId()))
                                                    .then(threadRepository.decrementPostCount(sourceThreadId, request.postIds().size()))
                                                    .then(findThread(savedThread.getId(), viewerContext))
                                                    .flatMap(thread -> enrichSingleThreadWithData(thread, viewerContext))
                                    );

                        },
                        List.of(
                                new ValidationRule(
                                        ThreadEntity::getIsDeleted,
                                        "Cannot split from a deleted thread",
                                        ErrorCode.VALIDATION_FAILED
                                ),
                                new ValidationRule(
                                        thread -> request.postIds() == null || request.postIds().isEmpty(),
                                        "At least one post must be selected to split",
                                        ErrorCode.VALIDATION_FAILED
                                )
                        ),
                        true
                ));
    }

    // ==================== ADMIN ACTIONS ====================

    @Override
    public Mono<Void> permanentlyDeleteThread(UUID threadId, ViewerContext viewerContext) {
        return ModerationAction.THREAD_PERMANENTLY_DELETED.checkPermission(viewerContext)
                .then(findThread(threadId, viewerContext))
                .flatMap(thread -> {
                    return threadEditHistoryRepository.deleteByThreadId(thread.getId())
                            .then(threadRepository.delete(thread));
                })
                .as(transactionalOperator::transactional);
    }

    // ==================== REFERENCE DATA ====================

    @Override
    public Flux<ThreadTypeDefinitionEntity> getThreadTypes() {
        return threadTypeDefinitionRepository.findAllByOrderByDisplayNameASC();
    }

    @Override
    public Flux<ThreadStatusDefinitionEntity> getThreadStatuses() {
        return threadStatusDefinitionRepository.findAllByOrderByDisplayNameASC();
    }

    // ==================== PRIVATE HELPERS ====================

    private Mono<ThreadEntity> findThread(UUID threadId, ViewerContext viewerContext) {
        UUID viewerId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();
        boolean isVerified = viewerContext.isVerified();

        return threadRepository.findById(threadId)
                .switchIfEmpty(Mono.error(new ApiException(
                        "Thread not found",
                        ErrorCode.RESOURCE_NOT_FOUND
                )))
                .flatMap(thread ->
                        categoryRepository.isCategoryVisible(
                                        thread.getCategoryId(),
                                        viewerId,
                                        isAdmin,
                                        isModeratorOrAdmin,
                                        isVerified
                                )
                                .flatMap(visible -> {
                                    if(!visible){
                                        return Mono.error(new ApiException(
                                                "You do not have permission to access this thread",
                                                ErrorCode.FORBIDDEN
                                        ));
                                    }
                                    return Mono.just(thread);
                                })
                );
    }

    private Mono<ThreadEntity> findActiveThread(UUID threadId, ViewerContext viewerContext) {
        return findThread(threadId, viewerContext)
                .flatMap(thread -> {
                    if (thread.getIsDeleted()) {
                        return Mono.error(new ApiException("Cannot modify a deleted thread", ErrorCode.VALIDATION_FAILED));
                    }
                    return Mono.just(thread);
                });
    }

    private Mono<Void> validateCategoryExists(UUID categoryId) {
        return categoryRepository.findById(categoryId)
                .switchIfEmpty(Mono.error(new ApiException(
                        "Category with id '" + categoryId + "' not found",
                        ErrorCode.RESOURCE_NOT_FOUND)))
                .flatMap(category -> {
                    if (!category.getIsActive()) {
                        return Mono.error(new ApiException(
                                "Cannot move thread to inactive category",
                                ErrorCode.VALIDATION_FAILED
                        ));
                    }
                    return Mono.empty();
                });
    }

    private Mono<Void> validateThreadsExist(UUID sourceThreadId, UUID destinationThreadId) {
        return Mono.zip(
                threadRepository.existsById(sourceThreadId),
                threadRepository.existsById(destinationThreadId)
        ).flatMap(tuple -> {
            if (!tuple.getT1()) {
                return Mono.error(new ApiException("Source thread not found", ErrorCode.RESOURCE_NOT_FOUND));
            }
            if (!tuple.getT2()) {
                return Mono.error(new ApiException("Target thread not found", ErrorCode.RESOURCE_NOT_FOUND));
            }
            return Mono.empty();
        });
    }

    private Mono<Object> validateThreadsNotIdentical(UUID sourceThreadId, UUID destinationThreadId) {
        if (sourceThreadId.equals(destinationThreadId)) {
            return Mono.error(new ApiException("Cannot merge a thread with itself", ErrorCode.VALIDATION_FAILED));
        }
        return Mono.empty();
    }

    private Mono<Void> validateThreadsNotDeleted(UUID sourceThreadId, UUID destinationThreadId) {
        return Mono.zip(
                threadRepository.existsByIdAndIsDeletedFalse(sourceThreadId),
                threadRepository.existsByIdAndIsDeletedFalse(destinationThreadId)
        ).flatMap(tuple -> {

            if (!tuple.getT1()) {
                return Mono.error(new ApiException("Source thread is deleted", ErrorCode.VALIDATION_FAILED));
            }
            if (!tuple.getT2()) {
                return Mono.error(new ApiException("Target thread is deleted", ErrorCode.VALIDATION_FAILED));
            }
            return Mono.empty();
        });
    }

    private Mono<Void> validatePostsExist(List<UUID> postIds) {
        return postRepository.countPostsInIds(postIds)
                .flatMap(count -> {
                    if (count != postIds.size()) {
                        return Mono.error(new ApiException("One or more posts not found", ErrorCode.RESOURCE_NOT_FOUND));
                    }
                    return Mono.empty();
                });
    }

    private Mono<Void> validatePostsBelongToThread(List<UUID> postIds, UUID threadId) {
        return postRepository.countPostsInIdsAndThread(postIds, threadId)
                .flatMap(count -> {
                    if (count != postIds.size()) {
                        return Mono.error(new ApiException("One or more posts do not belong to the source thread", ErrorCode.VALIDATION_FAILED));
                    }
                    return Mono.empty();
                });
    }

    private Mono<CategoryEntity> validateCategoryVisible(UUID categoryId, ViewerContext viewerContext) {
        UUID viewerId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();
        boolean isVerified = viewerContext.isVerified();

        return categoryRepository.findById(categoryId)
                .switchIfEmpty(Mono.error(new ApiException(
                        "Category not found",
                        ErrorCode.RESOURCE_NOT_FOUND
                )))
                .flatMap(category -> categoryRepository.isCategoryVisible(category.getId(), viewerId, isAdmin, isModeratorOrAdmin, isVerified)
                        .flatMap(visible -> {
                            if(!visible){
                                return Mono.error(new ApiException(
                                        "You do not have permission to view this category",
                                        ErrorCode.FORBIDDEN
                                ));
                            }
                            return Mono.just(category);
                        })
                );
    }


    private Mono<ThreadEntity> createAndSaveThread(CreateThreadRequest request, String userId, List<String> normalizedTags) {
        // 3. Create thread entity
        ThreadEntity thread = ThreadEntity.builder()
                .title(request.getTitle())
                .creatorId(UUID.fromString(userId))
                .categoryId(request.getCategoryId())
                .threadType(request.getThreadType())
                .threadStatus(ThreadStatus.OPEN)
                .contentWarningType(request.getContentWarningType())
                .contentWarningCustomText(request.getContentWarningCustomText())
                .tags(normalizedTags)
                .viewCount(0)
                .lastActivityAt(Instant.now())
                .build();

        return threadRepository.save(thread);
    }


    private <T> Mono<T> performUserAction(
            UUID threadId,
            ViewerContext viewerContext,
            String actionDescription,
            Function<ThreadEntity, Mono<T>> action,
            Predicate<ThreadEntity> validator,
            String validationErrorMessage
    ) {
        return findThread(threadId, viewerContext)
                .flatMap(thread -> {

                    if (!thread.getCreatorId().toString().equals(viewerContext.getUserId())) {
                        return Mono.error(new ApiException("Only thread creator can " + actionDescription, ErrorCode.FORBIDDEN));
                    }

                    if (thread.getIsDeleted()) {
                        return Mono.error(new ApiException(
                                "Cannot modify a deleted thread",
                                ErrorCode.VALIDATION_FAILED
                        ));
                    }

                    if (validator != null && !validator.test(thread)) {
                        return Mono.error(new ApiException(
                                validationErrorMessage,
                                ErrorCode.VALIDATION_FAILED
                        ));
                    }

                    return action.apply(thread);
                })
                .as(transactionalOperator::transactional);
    }

    private record ValidationRule(Predicate<ThreadEntity> condition, String errorMessage, ErrorCode errorCode) {
        public ValidationRule(Predicate<ThreadEntity> condition, String errorMessage) {
            this(condition, errorMessage, ErrorCode.VALIDATION_FAILED);
        }
    }

    private <T> Mono<T> performModeratorAction(
            UUID threadId,
            ViewerContext viewerContext,
            Function<ThreadEntity, Mono<T>> action,
            List<ValidationRule> validators,
            boolean requireActive
    ) {
        // No generic role check here - let each action's checkPermission handle it
        Mono<ThreadEntity> threadMono = requireActive ? findActiveThread(threadId, viewerContext) : findThread(threadId, viewerContext);

        return threadMono
                .flatMap(thread -> {
                    for (ValidationRule rule : validators) {
                        if (rule.condition().test(thread)) {
                            return Mono.error(new ApiException(rule.errorMessage, rule.errorCode));
                        }
                    }

                    return action.apply(thread);
                })
                .as(transactionalOperator::transactional);
    }


    /**
     * Enriches a single thread with all related data using batch fetching.
     * Uses the same batch approach as the listing endpoint.
     */
    private Mono<ThreadResponse> enrichSingleThreadWithData(
            ThreadEntity thread,
            ViewerContext viewerContext
    ) {

        UUID viewerId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();
        boolean isVerified = viewerContext.isVerified();

        // Get all userId maps
        List<UUID> allUserIds = Stream.of(thread.getCreatorId(), thread.getResolvedByUserId(), thread.getLockedBy())
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Mono<Map<UUID, UserProjection>> usersMap = allUserIds.isEmpty()
                ? Mono.just(Map.of())
                : appUserRepository.findUserProjectionsByKeycloakIds(
                        allUserIds, viewerId, isAdmin, isModeratorOrAdmin)
                .collectMap(UserProjection::keycloak_id);

        return Mono.zip(
                categoryRepository.findCategoryProjectionById(
                            thread.getCategoryId(), viewerId, isAdmin, isModeratorOrAdmin, isVerified
                        )
                        .defaultIfEmpty(CategoryProjection.EMPTY),

                categoryTagRepository.findByCategoryId(thread.getCategoryId())
                        .map(CategoryTagEntity::toCategoryTagDetails)
                        .collectList()
                        .defaultIfEmpty(List.of()),

                bookmarkService.isBookmarked(thread.getId(), viewerContext)
                        .defaultIfEmpty(false),

                bookmarkService.getBookmarkCountForThread(thread.getId(), viewerContext)
                        .defaultIfEmpty(0L),

                watchThreadService.isWatchingThread(thread.getId(), viewerContext)
                        .defaultIfEmpty(false),

                postRepository.findPostProjectionById(
                                thread.getBestAnswerPostId(), viewerId, isAdmin, isModeratorOrAdmin, isVerified
                        )
                        .defaultIfEmpty(PostProjection.EMPTY),

                usersMap

        ).map(tuple -> {
            CategoryProjection category = tuple.getT1();

            List<CategoryTagDetails> categoryTags = tuple.getT2();

            Boolean isBookmarked = tuple.getT3();

            Long bookmarkCount = tuple.getT4();

            Boolean isWatched = tuple.getT5();

            PostProjection bestAnswerPost = tuple.getT6();

            Map<UUID, UserProjection> users = tuple.getT7();



            UserProjection creator =  users.getOrDefault(thread.getCreatorId(), null);

            UserProjection resolvedBy = users.getOrDefault(thread.getResolvedByUserId(), null);

            UserProjection lockedBy = users.getOrDefault(thread.getLockedBy(), null);


            Boolean isCategoryVisible = category.id() != null && Boolean.TRUE.equals(category.is_category_visible());

            CategoryDetails categoryDetails = category.id() != null ? category.toCategoryDetailsWithParent() : CategoryDetails.defaultCategory();

            PostDetails bestAnswerPostDetails = bestAnswerPost.post_id() != null ? bestAnswerPost.toPostDetails(viewerContext) : null;

            UserDetails creatorDetails = creator != null ? creator.toUserDetails(viewerContext) : UserDetails.defaultUser();

            UserDetails resolvedByDetails = resolvedBy != null ? resolvedBy.toUserDetails(viewerContext) : null;

            UserDetails lockedByDetails = lockedBy != null ? lockedBy.toUserDetails(viewerContext) : null;

            return mapResponseWithData(
                    thread,
                    categoryDetails,
                    categoryTags,
                    isBookmarked,
                    bookmarkCount,
                    isWatched,
                    bestAnswerPostDetails,
                    creatorDetails,
                    resolvedByDetails,
                    lockedByDetails,
                    isCategoryVisible
            );
        });
    }

    /**
     * Enriches a list of threads with batch-fetched data (categories, creators, bookmarks, watches).
     * Uses batch fetching to avoid N+1 queries.
     */
    private Mono<EnrichedThreadData> enrichThreadWithBatchData(
            List<ThreadEntity> threads,
            UUID currentUserId,
            ViewerContext viewerContext
    ) {
        if (threads.isEmpty()) {
            return Mono.just(new EnrichedThreadData(
                    List.of(),
                    List.of(),
                    Map.of(),
                    List.of(),
                    Map.of()
            ));
        }

        UUID viewerId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();
        boolean isVerified = viewerContext.isVerified();

        // Extract IDs for batch fetching
        List<UUID> categoryIds = threads.stream()
                .map(ThreadEntity::getCategoryId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        List<UUID> threadIds = threads.stream()
                .map(ThreadEntity::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        List<UUID> bestAnswerPostIds = threads.stream()
                .map(ThreadEntity::getBestAnswerPostId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        // Batch fetch all data in parallel
        Mono<Map<UUID, CategoryProjection>> categoriesMap = categoryIds.isEmpty()
                ? Mono.just(Map.of())
                : categoryRepository.findCategoryProjectionsByIds(categoryIds, viewerId, isAdmin, isModeratorOrAdmin, isVerified)
                        .collectMap(CategoryProjection::id);

        // Batch fetch category tags for all categories
        Mono<List<CategoryTagWithCategoryId>> flatTagsListMono = categoryIds.isEmpty()
                ? Mono.just(List.of())
                : categoryTagRepository
                    .findTagsByCategoryId(categoryIds)
                    .collectList()
                  .defaultIfEmpty(List.of());

        Mono<Map<UUID, Boolean>> bookmarkStatusMap = threadIds.isEmpty()
                ? Mono.just(Map.of())
                : threadBookmarkRepository.findBookmarkStatusForThreads(currentUserId, threadIds)
                        .collectMap(BookmarkStatusRecord::thread_id, BookmarkStatusRecord::is_bookmarked)
                  .defaultIfEmpty(Map.of());

        Mono<Map<UUID, Long>> bookmarkCountMap = threadIds.isEmpty()
                ? Mono.just(Map.of())
                : threadBookmarkRepository.findBookmarkCountsForThreads(threadIds)
                        .collectMap(BookmarkCountRecord::thread_id, BookmarkCountRecord::count)
                  .defaultIfEmpty(Map.of());

        Mono<Map<UUID, Boolean>> watchStatusMap = threadIds.isEmpty()
                ? Mono.just(Map.of())
                : watchThreadRepository.findWatchStatusForThreads(currentUserId, threadIds)
                        .collectMap(WatchStatusRecord::thread_id, WatchStatusRecord::is_watched)
                  .defaultIfEmpty(Map.of());

        Mono<Map<UUID, PostProjection>> bestAnswerPostsMap = bestAnswerPostIds.isEmpty()
                ? Mono.just(Map.of())
                : postRepository.findPostProjectionsByIds(bestAnswerPostIds, viewerId, isAdmin, isModeratorOrAdmin, isVerified)
                        .collectMap(PostProjection::post_id);

        // Get all userId maps
        List<UUID> allUserIds = threads.stream()
                .flatMap(thread -> Stream.of(thread.getCreatorId(), thread.getResolvedByUserId(), thread.getLockedBy()))
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Mono<Map<UUID, UserProjection>>  usersMap = allUserIds.isEmpty()
                ? Mono.just(Map.of())
                : appUserRepository.findUserProjectionsByKeycloakIds(allUserIds, viewerId, isAdmin, isModeratorOrAdmin)
                        .collectMap(UserProjection::keycloak_id);

        return Mono.zip(
                categoriesMap,
                flatTagsListMono,
                bookmarkStatusMap,
                bookmarkCountMap,
                watchStatusMap,
                bestAnswerPostsMap,
                usersMap
        ).map(tuple -> {
            Map<UUID, CategoryProjection> categories = tuple.getT1();

            List<CategoryTagWithCategoryId> flatTagsList = tuple.getT2();

            Map<UUID, Boolean> bookmarkStatus = tuple.getT3();

            Map<UUID, Long> bookmarkCount = tuple.getT4();

            Map<UUID, Boolean> watchStatus = tuple.getT5();

            Map<UUID, PostProjection> bestAnswerPosts = tuple.getT6();

            Map<UUID, UserProjection> users = tuple.getT7();



            Map<UUID, List<CategoryTagDetails>> categoryTags = flatTagsList.stream()
                    .collect(Collectors.groupingBy(
                            CategoryTagWithCategoryId::category_id,
                            Collectors.mapping(CategoryTagWithCategoryId::toCategoryTagDetails,
                                    Collectors.toList())
                    ));

            List<ThreadResponse> responses = threads.stream()
                    .map(thread -> {

                        CategoryProjection category = categories.getOrDefault(thread.getCategoryId(), null);

                        UUID bestAnswerPostId = thread.getBestAnswerPostId();

                        PostProjection bestAnswerPost = bestAnswerPostId != null
                                ?  bestAnswerPosts.getOrDefault(bestAnswerPostId, PostProjection.EMPTY)
                                : PostProjection.EMPTY;

                        UserProjection creator =  users.getOrDefault(thread.getCreatorId(), null);

                        UserProjection resolvedBy = users.getOrDefault(thread.getResolvedByUserId(), null);

                        UserProjection lockedBy = users.getOrDefault(thread.getLockedBy(), null);



                        Boolean isCategoryVisible = category != null  && Boolean.TRUE.equals(category.is_category_visible());

                        CategoryDetails categoryDetails = category != null ? category.toMinimalCategoryDetails() : CategoryDetails.defaultCategory();

                        List<CategoryTagDetails> categoryTagsDetails = categoryTags.getOrDefault(thread.getCategoryId(), List.of());

                        Boolean isBookmarked = bookmarkStatus.getOrDefault(thread.getId(), false);

                        Long bookmarkCountDetail =  bookmarkCount.getOrDefault(thread.getId(), 0L);

                        Boolean isWatched =  watchStatus.getOrDefault(thread.getId(), false);

                        PostDetails bestAnswerPostDetails = bestAnswerPost.post_id() != null ? bestAnswerPost.toMinimalPostDetails() : null;

                        UserDetails creatorDetails = creator != null ? creator.toMinimalUserDetails(viewerContext) : UserDetails.defaultUser();

                        UserDetails resolvedByDetails = resolvedBy != null ? resolvedBy.toMinimalUserDetails(viewerContext) : null;

                        UserDetails lockedByDetails = lockedBy != null ? lockedBy.toMinimalUserDetails(viewerContext) : null;


                        return mapResponseWithData(
                                thread,
                                categoryDetails,
                                categoryTagsDetails,
                                isBookmarked,
                                bookmarkCountDetail,
                                isWatched,
                                bestAnswerPostDetails,
                                creatorDetails,
                                resolvedByDetails,
                                lockedByDetails,
                                isCategoryVisible
                        );
                    })
                    .toList();

            return new EnrichedThreadData(
                    responses,
                    threads,
                    categories,
                    flatTagsList,
                    users
            );

        });

    }

    private ThreadResponse mapResponseWithData(
            ThreadEntity thread,
            CategoryDetails category,
            List<CategoryTagDetails> categoryTags,
            Boolean isBookmarked,
            Long bookmarkCount,
            Boolean isWatched,
            PostDetails bestAnswerPostDetails,
            UserDetails creatorDetails,
            UserDetails resolvedByDetails,
            UserDetails lockedByDetails,
            Boolean isCategoryVisible
            ) {

        EnumDetailResponse threadTypeDetail =  thread.getThreadType().toDetail();

        EnumDetailResponse threadStatusDetail = thread.getThreadStatus().toDetail();

        EnumDetailResponse contentWarningTypeDetail = thread.getContentWarningType().toDetail();

        if(!Boolean.TRUE.equals(isCategoryVisible)){
            return ThreadResponse.builder()
                    .id(thread.getId())
                    .title("[Content Unavailable]")
                    .canView(false)
                    .build();
        }

        return ThreadResponse.builder()
                .id(thread.getId())

                // Category/Category tag references
                .category(category)
                .categoryTags(categoryTags)

                .title(thread.getTitle())

                // Creator reference
                .creator(creatorDetails)

                .threadType(threadTypeDetail)
                .threadStatus(threadStatusDetail)

                .contentWarningType(contentWarningTypeDetail)
                .contentWarningCustomText(thread.getContentWarningCustomText())

                .isSticky(thread.getIsSticky())
                .isFeatured(thread.getIsFeatured())
                .isBookmarked(isBookmarked)
                .isWatched(isWatched)

                .bookmarkCount((bookmarkCount.intValue()))
                .postCount(thread.getPostCount())
                .viewCount(thread.getViewCount())

                .bestAnswerPost(bestAnswerPostDetails)
                .resolvedAt(thread.getResolvedAt())
                .resolvedBy(resolvedByDetails)

                // lock metadata
                .lockReason(thread.getLockReason())
                .lockedBy(lockedByDetails)
                .lockedAt(thread.getLockedAt())
                .lockExpiresAt(thread.getLockExpiresAt())

                // Edit metadata
                .lastEditedAt(thread.getUpdatedAt())

                // Timestamps
                .createdAt(thread.getCreatedAt())
                .updatedAt(thread.getUpdatedAt())
                .lastActivityAt(thread.getLastActivityAt())

                .canView(true)
                .build();
    }

    private record EnrichedThreadData(
            List<ThreadResponse> responses,
            List<ThreadEntity> threads,
            Map<UUID, CategoryProjection> categories,
            List<CategoryTagWithCategoryId> flatTags,
            Map<UUID, UserProjection> users
    ) {}

    private FilterMetadata<ThreadFilterDto> buildThreadFilters(EnrichedThreadData data) {
        // Restrict filter aggregation strictly to visible threads based on category projection visibility
        List<ThreadEntity> visibleThreads = data.threads().stream()
                .filter(thread -> {
                    CategoryProjection category = data.categories().get(thread.getCategoryId());
                    return category != null && Boolean.TRUE.equals(category.is_category_visible());
                })
                .toList();

        // Build creator options
        List<FilterOption> creatorOptions = data.users().values().stream()
                .map(entry -> {
                    UserDetails creator = entry.toUserDetails(null);
                    long count = visibleThreads.stream()
                            .filter(thread -> thread.getCreatorId() != null && thread.getCreatorId().equals(creator.getUserId()))
                            .count();

                    return  FilterOption.ofUser(
                            creator.getUserId(),
                            creator.getDisplayName(),
                            creator.getAvatarUrl(),
                            creator.getInitials(),
                            count
                    );
                })
                .filter(option -> option.getCount() > 0)
                .sorted(Comparator.comparing(FilterOption::getLabel))
                .toList();

        // Build category options (restricted to categories with visible projections)
        List<FilterOption> categoryOptions = data.categories().values().stream()
                .filter(category -> Boolean.TRUE.equals(category.is_category_visible()))
                .map(entry -> {
                    CategoryDetails category = entry.toCategoryDetails();
                    long count = visibleThreads.stream()
                            .filter(thread -> thread.getCategoryId().equals(category.getId()))
                            .count();

                    return FilterOption.ofEntity(
                            category.getId(),
                            category.getName(),
                            category.getSlug(),
                            count
                    );
                })
                .filter(option -> option.getCount() > 0)
                .sorted(Comparator.comparing(FilterOption::getLabel))
                .toList();


        // Build tag options - counting UNIQUE threads per tag
        Map<UUID, List<CategoryTagWithCategoryId>> categoryTagsMap = data.flatTags.stream() // map of category -> list of tags
                .collect(Collectors.groupingBy(CategoryTagWithCategoryId::category_id));

        // Count unique threads per tag using Sets
        Map<UUID, Set<UUID>> tagToThreads = new HashMap<>();
        for (ThreadEntity thread : visibleThreads) {
            UUID categoryId = thread.getCategoryId();
            UUID threadId = thread.getId();

            // Get tags for this category
            List<CategoryTagWithCategoryId> categoryTags = categoryTagsMap.getOrDefault(categoryId, List.of());

            // Increment count for each tag in this category
            for (CategoryTagWithCategoryId tag : categoryTags) {
                tagToThreads.computeIfAbsent(tag.id(), k -> new HashSet<>()).add(threadId);
            }

        }

        // Build FilterOption from unique tags
        List<FilterOption> tagOptions = data.flatTags().stream()
                .collect(Collectors.toMap(
                        CategoryTagWithCategoryId::id,
                        Function.identity(),
                        (existing, replacement) -> existing
                ))
                .values()
                .stream()
                .map(tag -> FilterOption.ofEntity(
                        tag.id(),
                        tag.name(),
                        tag.slug(),
                        (long) tagToThreads.getOrDefault(tag.id(), Set.of()).size()
                ))
                .filter(option -> option.getCount() > 0)
                .sorted(Comparator.comparing(FilterOption::getLabel))
                .toList();

        // Build thread type options
        Map<ThreadType, Long> threadTypeCounts = visibleThreads.stream()
                .map(ThreadEntity::getThreadType)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(
                        Function.identity(),
                        Collectors.counting()
                ));

        List<FilterOption> threadTypeOptions = Arrays.stream(ThreadType.values())
                .map(threadType -> FilterOption.ofEnum(
                        threadType.getDisplayName(),
                        threadType.name(),
                        threadType.getDescription(),
                        threadTypeCounts.getOrDefault(threadType, 0L)))
                .filter(option -> option.getCount() > 0)
                .toList();

        // Built thread status options
        Map<ThreadStatus, Long> threadStatusCounts = visibleThreads.stream()
                .map(ThreadEntity::getThreadStatus)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(
                        Function.identity(),
                        Collectors.counting()
                ));

        List<FilterOption> threadStatusOptions = Arrays.stream(ThreadStatus.values())
                .map(threadStatus -> FilterOption.ofEnum(
                        threadStatus.getDisplayName(),
                        threadStatus.name(),
                        threadStatus.getDescription(),
                        threadStatusCounts.getOrDefault(threadStatus, 0L)))
                .filter(option -> option.getCount() > 0)
                .toList();


        ThreadFilterDto threadFilters = ThreadFilterDto.builder()
                .creators(creatorOptions)
                .categories(categoryOptions)
                .tags(tagOptions)
                .threadTypes(threadTypeOptions)
                .threadStatuses(threadStatusOptions)
                .build();


        return FilterMetadata.<ThreadFilterDto>builder()
                .filters(threadFilters)
                .sortOptions(getThreadSortOptions())
                .build();
    }

    private List<SortOption> getThreadSortOptions(){
        return Arrays.stream(
                ThreadSortField.values())
                .map(ThreadSortField::toSortOption)
                .toList();
    }

}


