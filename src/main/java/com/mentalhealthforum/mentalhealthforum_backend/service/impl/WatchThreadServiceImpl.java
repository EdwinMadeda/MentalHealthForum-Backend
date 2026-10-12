package com.mentalhealthforum.mentalhealthforum_backend.service.impl;

import com.mentalhealthforum.mentalhealthforum_backend.dto.PaginatedResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.ViewerContext;
import com.mentalhealthforum.mentalhealthforum_backend.dto.discovery.BookmarkStatusRecord;
import com.mentalhealthforum.mentalhealthforum_backend.dto.forumCategoriesHierarchicalAndTagged.CategoryDetails;
import com.mentalhealthforum.mentalhealthforum_backend.dto.forumCategoriesHierarchicalAndTagged.CategoryProjection;
import com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.ThreadDetails;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.UserProjection;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserDetails;
import com.mentalhealthforum.mentalhealthforum_backend.dto.discovery.WatchThreadRecord;
import com.mentalhealthforum.mentalhealthforum_backend.dto.discovery.WatchThreadResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.FilterMetadata;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.FilterOption;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.SortOption;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.WatchThreadFilterDto;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ErrorCode;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ThreadStatus;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ThreadType;
import com.mentalhealthforum.mentalhealthforum_backend.enums.listings.WatchThreadSortField;
import com.mentalhealthforum.mentalhealthforum_backend.exception.error.ApiException;
import com.mentalhealthforum.mentalhealthforum_backend.exception.error.InvalidPaginationException;
import com.mentalhealthforum.mentalhealthforum_backend.model.WatchThreadEntity;
import com.mentalhealthforum.mentalhealthforum_backend.repository.*;
import com.mentalhealthforum.mentalhealthforum_backend.service.AppUserService;
import com.mentalhealthforum.mentalhealthforum_backend.service.CategoryService;
import com.mentalhealthforum.mentalhealthforum_backend.service.WatchThreadService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class WatchThreadServiceImpl implements WatchThreadService {

    private static final Logger log = LoggerFactory.getLogger(WatchThreadServiceImpl.class);

    private final TransactionalOperator transactionalOperator;
    private final WatchThreadRepository watchThreadRepository;
    private final ThreadRepository threadRepository;
    private final ThreadBookmarkRepository threadBookmarkRepository;
    private final CategoryRepository categoryRepository;
    private final CategoryService categoryService;
    private final AppUserRepository appUserRepository;
    private final AppUserService appUserService;

    public WatchThreadServiceImpl(
            TransactionalOperator transactionalOperator,
            WatchThreadRepository watchThreadRepository,
            ThreadRepository threadRepository,
            ThreadBookmarkRepository threadBookmarkRepository,
            CategoryRepository categoryRepository, CategoryService categoryService,
            AppUserRepository appUserRepository,
            AppUserService appUserService) {
        this.transactionalOperator = transactionalOperator;
        this.watchThreadRepository = watchThreadRepository;
        this.threadRepository = threadRepository;
        this.threadBookmarkRepository = threadBookmarkRepository;
        this.categoryRepository = categoryRepository;
        this.categoryService = categoryService;
        this.appUserRepository = appUserRepository;
        this.appUserService = appUserService;
    }

    @Override
    public Mono<WatchThreadResponse> watchThread(UUID threadId, ViewerContext viewerContext){
        UUID userId = UUID.fromString(viewerContext.getUserId());

        return validateThreadVisible(threadId, viewerContext)
                .then(checkNotAlreadyWatching(userId, threadId))
                .then(createWatch(threadId, viewerContext))
                .flatMap(watchThread -> enrichSingleWatchedThreadWithData(watchThread, viewerContext))
                .as(transactionalOperator::transactional);
    }

    @Override
    public Mono<Void> unwatchThread(UUID threadId, ViewerContext viewerContext){
        UUID userId = UUID.fromString(viewerContext.getUserId());

        return watchThreadRepository.deleteByUserIdAndThreadId(userId, threadId)
                .as(transactionalOperator::transactional);
    }

    @Override
    public Mono<Boolean> isWatchingThread(UUID threadId, ViewerContext viewerContext){
        UUID userId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();
        boolean isVerified = viewerContext.isVerified();

        return  watchThreadRepository.existsVisibleByUserIdAndThreadId(userId, threadId, isAdmin, isModeratorOrAdmin, isVerified);
    }

    @Override
    public Mono<PaginatedResponse<WatchThreadResponse>> getWatchThreads(
            int page,
            int size,
            UUID categoryId,
            UUID creatorId,
            ThreadType threadType,
            ThreadStatus threadStatus,
            Boolean hasContentWarning,
            Boolean isBookmarked,
            Boolean notificationEnabled,
            String search,
            WatchThreadSortField sortBy,
            String sortDirection,
            ViewerContext viewerContext
    ){

        if(page < 0 || size <= 0){
            throw new InvalidPaginationException();
        }

        int offset = page * size;

        UUID viewerId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();
        boolean isVerified = viewerContext.isVerified();

        String effectiveThreadType =  threadType != null? threadType.name() : null;
        String effectiveThreadStatus  = threadStatus != null? threadStatus.name() : null;
        String effectiveSearch = (search == null || search.isBlank()) ? null : search.trim();

        WatchThreadSortField sortByField = sortBy != null? sortBy : WatchThreadSortField.DEFAULT;
        String effectiveSortDirection = sortByField.determineSortDirection(sortDirection);

        return watchThreadRepository.findPaginatedByUserId(
                        viewerId,
                        isAdmin, isModeratorOrAdmin, isVerified,
                        categoryId, creatorId, effectiveThreadType, effectiveThreadStatus,
                        hasContentWarning, isBookmarked, notificationEnabled,
                        effectiveSearch,
                        sortByField.getValue(), effectiveSortDirection,
                        size, offset
                )
                .collectList()
                .zipWith(watchThreadRepository.countByUserIdWithFilters(
                        viewerId,
                        isAdmin, isModeratorOrAdmin, isVerified,
                        categoryId, creatorId, effectiveThreadType, effectiveThreadStatus,
                        hasContentWarning, isBookmarked, notificationEnabled,
                        effectiveSearch)
                )
                .flatMap(tuple -> {
                    List<WatchThreadRecord> records = tuple.getT1();
                    long totalCount = tuple.getT2();

                    if(records.isEmpty()){
                        FilterMetadata<Object> filters = FilterMetadata.builder()
                                .sortOptions(getWatchThreadSortOptions())
                                .build();
                        return Mono.just(new PaginatedResponse<>(List.of(), page, size, totalCount, filters));
                    }
                    return enrichWatchedThreadsWithBatchData(records, viewerContext)
                            .map(enriched -> {

                                FilterMetadata<WatchThreadFilterDto> filters = buildWatchThreadFilter(enriched);

                                return new PaginatedResponse<>(enriched.responses, page, size, totalCount, filters);
                            });
                });

    }

    @Override
    public Mono<Long> getWatchThreadCount(ViewerContext viewerContext){
        UUID userId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();
        boolean isVerified = viewerContext.isVerified();

        return watchThreadRepository.countVisibleByUserId(userId, isAdmin, isModeratorOrAdmin, isVerified);
    }

    // ==================== PRIVATE HELPERS ====================

    private Mono<Void> validateThreadVisible(UUID threadId, ViewerContext viewerContext) {
        UUID viewerId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();
        boolean isVerified = viewerContext.isVerified();

        return threadRepository.findById(threadId)
                .switchIfEmpty(Mono.error(new ApiException("Thread not found", ErrorCode.RESOURCE_NOT_FOUND)))
                .flatMap(thread ->
                        categoryRepository.isCategoryVisible(thread.getCategoryId(), viewerId, isAdmin, isModeratorOrAdmin, isVerified)
                                .flatMap(visible -> {
                                    if (!visible) {
                                        return Mono.error(new ApiException("You do not have permission to access this thread", ErrorCode.FORBIDDEN));
                                    }
                                    return Mono.empty();
                                })
                );
    }

    private Mono<Void> checkNotAlreadyWatching(UUID userId, UUID threadId) {
        return watchThreadRepository.existsByUserIdAndThreadId(userId, threadId)
                .flatMap(exists -> {
                    if(exists){
                        return Mono.error(new ApiException("Already watching this thread", ErrorCode.VALIDATION_FAILED));
                    }
                    return Mono.empty();
                });
    }

    private Mono<WatchThreadRecord> createWatch(UUID threadId, ViewerContext viewerContext) {
        UUID viewerId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();
        boolean isVerified = viewerContext.isVerified();

        WatchThreadEntity watchThreadEntity = WatchThreadEntity.builder()
                .userId(viewerId)
                .threadId(threadId)
                .notificationEnabled(false)
                .build();
        return watchThreadRepository.save(watchThreadEntity)
                .flatMap(watchThread -> watchThreadRepository.findWatchById(
                        watchThread.getId(),viewerId , isAdmin, isModeratorOrAdmin, isVerified)
                );
    }

    /**
     * Enriches single watch thread.
     */
    private Mono<WatchThreadResponse> enrichSingleWatchedThreadWithData(
            WatchThreadRecord record,
            ViewerContext viewerContext
    ) {

        UUID viewerId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();
        boolean isVerified = viewerContext.isVerified();

        return Mono.zip(
                appUserRepository.findUserProjectionByKeycloakId(
                        record.creator_id(), viewerId, isAdmin, isModeratorOrAdmin
                ).defaultIfEmpty(UserProjection.EMPTY),

                categoryRepository.findCategoryProjectionById(
                        record.category_id(),  viewerId, isAdmin, isModeratorOrAdmin, isVerified
                ).defaultIfEmpty(CategoryProjection.EMPTY),

                threadBookmarkRepository.existsByUserIdAndThreadId(viewerId, record.thread_id())

        ).map(tuple -> {
            UserProjection creator = tuple.getT1();
            CategoryProjection category = tuple.getT2();
            Boolean isBookmarked = tuple.getT3();

            UserDetails creatorDetails = creator.keycloak_id() != null ? creator.toUserDetails() : UserDetails.defaultUser();

            CategoryDetails categoryDetails = category.id() != null ? category.toCategoryDetailsWithParent() : CategoryDetails.defaultCategory();

            ThreadDetails threadDetails = record.toThreadProjection().toThreadDetails();

            return mapResponseWithData(record, threadDetails, creatorDetails, categoryDetails, isBookmarked);
        });
    }

    /**
     * Enriches a list of watched thread records with creator details using batch fetching.
     * Uses batch fetching to avoid N+1 queries.
     */
    private Mono<EnrichedWatchThreadData> enrichWatchedThreadsWithBatchData(
        List<WatchThreadRecord> records,
        ViewerContext viewerContext
    ){
        if(records.isEmpty()){
            return Mono.just(new EnrichedWatchThreadData(
                    List.of(),
                    List.of(),
                    Map.of(),
                    Map.of()
            ));
        }

        UUID viewerId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();
        boolean isVerified = viewerContext.isVerified();

        // Extract unique creator IDs
        List<UUID> creatorIds = records.stream()
                .map(WatchThreadRecord::creator_id)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        // Extract unique category IDs
        List<UUID> categoryIds = records.stream()
                .map(WatchThreadRecord::category_id)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        // Batch fetch all creators
        Mono<Map<UUID, UserProjection>> creatorsMap = appUserRepository
                .findUserProjectionsByKeycloakIds(
                        creatorIds, viewerId, isAdmin, isModeratorOrAdmin
                )
                .collectMap(UserProjection::keycloak_id)
                .defaultIfEmpty(new HashMap<>());

        // Batch fetch all categories
        Mono<Map<UUID, CategoryProjection>> categoriesMap = categoryRepository
                .findCategoryProjectionsByIds(
                        categoryIds, viewerId, isAdmin, isModeratorOrAdmin, isVerified
                )
                .collectMap(CategoryProjection::id)
                .defaultIfEmpty(new HashMap<>());

        // Batch fetch bookmark status (for each watched thread)
        List<UUID> threadIds = records.stream()
                .map(WatchThreadRecord::thread_id)
                .toList();

        Mono<Map<UUID, Boolean>> bookmarkStatusMap = threadBookmarkRepository
                .findBookmarkStatusForThreads(viewerId, threadIds)
                .collectMap(BookmarkStatusRecord::thread_id, BookmarkStatusRecord::is_bookmarked)
                .defaultIfEmpty(new HashMap<>());

        return Mono.zip(creatorsMap, categoriesMap, bookmarkStatusMap)
                .map(tuple -> {
                    Map<UUID, UserProjection> creators = tuple.getT1();
                    Map<UUID, CategoryProjection> categories = tuple.getT2();
                    Map<UUID, Boolean> bookmarkStatus = tuple.getT3();

                    List<WatchThreadResponse> responses = records.stream()
                            .map(record -> {

                                UserProjection creator = creators.getOrDefault(record.creator_id(), null);

                                CategoryProjection category = categories.getOrDefault(record.category_id(), null);



                                UserDetails creatorDetails =  creator != null ? creator.toMinimalUserDetails() : UserDetails.defaultUser();

                                CategoryDetails categoryDetails = category != null ? category.toMinimalCategoryDetails() : CategoryDetails.defaultCategory();

                                ThreadDetails threadDetails = record.toThreadProjection().toMinimalThreadDetails();

                                Boolean isBookmarked = bookmarkStatus.getOrDefault(record.thread_id(), false);


                                return mapResponseWithData(record, threadDetails, creatorDetails, categoryDetails, isBookmarked);
                            })
                            .toList();

                    return new EnrichedWatchThreadData(
                            responses,
                            records,
                            creators,
                            categories
                    );
                });
    }

    private WatchThreadResponse mapResponseWithData(
        WatchThreadRecord record,
        ThreadDetails threadDetails,
        UserDetails creatorDetails,
        CategoryDetails categoryDetails,
        Boolean isBookmarked
    ){

        return WatchThreadResponse.builder()
                .id(record.watch_id())
                .notificationEnabled(record.notification_enabled())
                .watchedAt(record.watched_at())
                .thread(threadDetails)
                .category(categoryDetails)
                .creator(creatorDetails)

                .isBookmarked(isBookmarked)
                .build();
    }

    private record EnrichedWatchThreadData(
            List<WatchThreadResponse> responses,
            List<WatchThreadRecord> records,
            Map<UUID, UserProjection> creators,
            Map<UUID, CategoryProjection> categories
    ) {}

    /**
     * Builds filter metadata from enriched watch thread data.
     */
    private FilterMetadata<WatchThreadFilterDto> buildWatchThreadFilter(EnrichedWatchThreadData data){
        // Builder creator options
        Map<UUID, Long> creatorCounts = data.records().stream()
                .collect(Collectors.groupingBy(
                        WatchThreadRecord::creator_id,
                        Collectors.counting()
                ));

        List<FilterOption> creatorOptions = data.creators.entrySet().stream()
                .map(entry -> {
                    UUID creatorId = entry.getKey();
                    UserDetails creator = entry.getValue().toUserDetails();
                    long count = creatorCounts.getOrDefault(creatorId, 0L);
                    return FilterOption.ofUser(
                            creatorId,
                            creator.getDisplayName(),
                            creator.getAvatarUrl(),
                            creator.getInitials(),
                            count
                    );
                })
                .sorted(Comparator.comparing(FilterOption::getLabel))
                .toList();

        // Builder category options
        Map<UUID, Long> categoryCounts = data.records().stream()
                .collect(Collectors.groupingBy(
                        WatchThreadRecord::category_id,
                        Collectors.counting()
                ));

        List<FilterOption> categoryOptions = data.categories().entrySet().stream()
                .map(entry -> {
                    UUID categoryId = entry.getKey();
                    CategoryDetails category = entry.getValue().toCategoryDetails();
                    long count = categoryCounts.getOrDefault(categoryId, 0L);
                    return FilterOption.ofEntity(
                            categoryId,
                            category.getName(),
                            category.getSlug(),
                            count
                    );
                })
                .sorted(Comparator.comparing(FilterOption::getLabel))
                .toList();

        // Build thread type options
        Map<ThreadType, Long> threadTypeCounts = data.records().stream()
                .map(record -> ThreadType.fromString(record.thread_type()))
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(
                        Function.identity(),
                        Collectors.counting()
                ));

        List<FilterOption> threadTypeOptions = Arrays.stream(ThreadType.values())
                .map(threadType -> FilterOption.ofEnum(
                        threadType.getDisplayName(),
                        threadType.name(),
                        threadTypeCounts.getOrDefault(threadType, 0L)
                ))
                .filter(option -> option.getCount() > 0)
                .toList();

        // Build thread status options
        Map<ThreadStatus, Long> threadStatusCounts = data.records().stream()
                .map(record -> ThreadStatus.fromString(record.thread_status()))
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(
                        Function.identity(),
                        Collectors.counting()
                ));

        List<FilterOption> threadStatusOptions = Arrays.stream(ThreadStatus.values())
                .map(threadStatus -> FilterOption.ofEnum(
                        threadStatus.getDisplayName(),
                        threadStatus.name(),
                        threadStatusCounts.getOrDefault(threadStatus, 0L)
                ))
                .filter(option -> option.getCount() > 0)
                .toList();

        WatchThreadFilterDto watchThreadFilters = WatchThreadFilterDto.builder()
                .creators(creatorOptions)
                .categories(categoryOptions)
                .threadTypes(threadTypeOptions)
                .threadStatuses(threadStatusOptions)
                .build();

        return FilterMetadata.<WatchThreadFilterDto>builder()
                .filters(watchThreadFilters)
                .sortOptions(getWatchThreadSortOptions())
                .build();

    }

    private List<SortOption> getWatchThreadSortOptions() {
        return Arrays.stream(
                WatchThreadSortField.values())
                .map(WatchThreadSortField::toSortOption)
                .toList();
    }

}
