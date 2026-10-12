package com.mentalhealthforum.mentalhealthforum_backend.service.impl;

import com.mentalhealthforum.mentalhealthforum_backend.dto.PaginatedResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.ViewerContext;
import com.mentalhealthforum.mentalhealthforum_backend.dto.discovery.FocusCategoryResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.discovery.ThreadCountRecord;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.FilterMetadata;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.SortOption;
import com.mentalhealthforum.mentalhealthforum_backend.dto.forumCategoriesHierarchicalAndTagged.CategoryDetails;
import com.mentalhealthforum.mentalhealthforum_backend.dto.forumCategoriesHierarchicalAndTagged.CategoryProjection;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ErrorCode;
import com.mentalhealthforum.mentalhealthforum_backend.enums.listings.FocusCategorySortField;
import com.mentalhealthforum.mentalhealthforum_backend.exception.error.ApiException;
import com.mentalhealthforum.mentalhealthforum_backend.exception.error.InvalidPaginationException;
import com.mentalhealthforum.mentalhealthforum_backend.model.FocusCategoryEntity;
import com.mentalhealthforum.mentalhealthforum_backend.model.CategoryEntity;
import com.mentalhealthforum.mentalhealthforum_backend.repository.FocusCategoryRepository;
import com.mentalhealthforum.mentalhealthforum_backend.repository.CategoryRepository;
import com.mentalhealthforum.mentalhealthforum_backend.repository.ThreadRepository;
import com.mentalhealthforum.mentalhealthforum_backend.service.CategoryService;
import com.mentalhealthforum.mentalhealthforum_backend.service.FocusCategoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class FocusCategoryServiceImpl implements FocusCategoryService {

    private static final Logger log = LoggerFactory.getLogger(FocusCategoryServiceImpl.class);

    private final TransactionalOperator transactionalOperator;
    private final FocusCategoryRepository focusCategoryRepository;
    private final CategoryService categoryService;
    private final CategoryRepository categoryRepository;
    private final ThreadRepository threadRepository;

    public FocusCategoryServiceImpl(
            TransactionalOperator transactionalOperator,
            FocusCategoryRepository focusCategoryRepository,
            CategoryService categoryService,
            CategoryRepository categoryRepository,
            ThreadRepository threadRepository) {
        this.transactionalOperator = transactionalOperator;
        this.focusCategoryRepository = focusCategoryRepository;
        this.categoryService = categoryService;
        this.categoryRepository = categoryRepository;
        this.threadRepository = threadRepository;
    }

    @Override
    public Mono<FocusCategoryResponse> addFocusCategory(UUID categoryId, ViewerContext viewerContext){
        UUID userId = UUID.fromString(viewerContext.getUserId());

        return validateCategoryVisible(categoryId, viewerContext)
                .then(checkNotAlreadyFocused(userId, categoryId))
                .then(createFocusCategory(userId, categoryId))
                .flatMap(category -> enrichSingleFocusCategoryWithData(category, viewerContext))
                .as(transactionalOperator::transactional);
    }

    @Override
    public Mono<Void> removeFocusCategory(UUID categoryId, ViewerContext viewerContext){
        UUID userId = UUID.fromString(viewerContext.getUserId());

        return focusCategoryRepository.deleteByUserIdAndCategoryId(userId, categoryId)
                .as(transactionalOperator::transactional);

    }

    @Override
    public Mono<Boolean> isCategoryFocused(UUID categoryId, ViewerContext viewerContext){
        UUID userId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();
        boolean isVerified = viewerContext.isVerified();

        return focusCategoryRepository.existsVisibleByUserIdAndCategoryId(userId, categoryId, isAdmin, isModeratorOrAdmin, isVerified);

    }

    @Override
    public Mono<PaginatedResponse<FocusCategoryResponse>> getFocusCategories(
            int page,
            int size,
            Boolean notificationEnabled, String search,
            FocusCategorySortField sortBy,
            String sortDirection,
            ViewerContext viewerContext
    ){

        if (page < 0 || size <= 0) {
            throw new InvalidPaginationException();
        }

        int offset = page * size;

        UUID viewerId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();
        boolean isVerified = viewerContext.isVerified();

        String effectiveSearch = (search == null || search.isBlank())? null : search.trim();

        FocusCategorySortField sortByField = sortBy != null? sortBy : FocusCategorySortField.DEFAULT;
        String effectiveSortDirection = sortByField.determineSortDirection(sortDirection);

        return focusCategoryRepository.findPaginatedByUserId(
                        viewerId,
                        isAdmin, isModeratorOrAdmin, isVerified,
                        notificationEnabled,
                        effectiveSearch,
                        sortByField.getValue(), effectiveSortDirection,
                        size, offset)
                .collectList()
                .zipWith(focusCategoryRepository.countByUserIdWithFilters(
                        viewerId,
                        isAdmin, isModeratorOrAdmin, isVerified,
                        notificationEnabled,
                        effectiveSearch))
                .flatMap(tuple -> {
                    List<FocusCategoryEntity> focusCategories = tuple.getT1();
                    long total = tuple.getT2();

                    FilterMetadata<Object> filters = FilterMetadata.builder()
                            .sortOptions(getFocusCategorySortOptions())
                            .build();

                    if(focusCategories.isEmpty()){
                        return Mono.just(new PaginatedResponse<>(List.of(), page, size, total, filters));
                    }

                    return enrichFocusCategoriesWithBatchData(focusCategories, viewerContext)
                            .map(enriched ->
                                    new PaginatedResponse<>(enriched, page, size, total, filters)
                            );
                });

    }

    @Override
    public Mono<Long> getFocusCategoriesCount(ViewerContext viewerContext){
        UUID userId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();
        boolean isVerified = viewerContext.isVerified();

        return focusCategoryRepository.countVisibleByUserId(userId, isAdmin, isModeratorOrAdmin, isVerified);
    }

    // ==================== PRIVATE HELPERS ====================

    private Mono<Void> validateCategoryVisible(UUID categoryId, ViewerContext viewerContext) {
        UUID viewerId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();
        boolean isVerified = viewerContext.isVerified();

        return categoryRepository.findById(categoryId)
                .switchIfEmpty(Mono.error(new ApiException("Category not found", ErrorCode.RESOURCE_NOT_FOUND)))
                .flatMap(category ->
                        categoryRepository.isCategoryVisible(category.getId(), viewerId, isAdmin, isModeratorOrAdmin, isVerified))
                .flatMap(visible -> {
                    if(!visible){
                        return Mono.error(new ApiException("You do not have permission to access this category", ErrorCode.FORBIDDEN));
                    }
                    return Mono.empty();
                })
                .then();
    }

    private Mono<Void> checkNotAlreadyFocused(UUID userId, UUID categoryId){
        return focusCategoryRepository.existsByUserIdAndCategoryId(userId, categoryId)
                .flatMap(exists ->{
                    if(exists){
                        return Mono.error(new ApiException("Category already in your focus list", ErrorCode.VALIDATION_FAILED));
                    }
                    return Mono.empty();
                });
    }

    private Mono<FocusCategoryEntity> createFocusCategory(UUID userId, UUID categoryId){
        FocusCategoryEntity focusCategory = FocusCategoryEntity.builder()
                .userId(userId)
                .categoryId(categoryId)
                .notificationEnabled(false)
                .createdAt(Instant.now())
                .build();
        return  focusCategoryRepository.save(focusCategory);
    }


    /**
     * Enriches a single focus category with category details and thread count.
     * Uses individual queries since only one item is being fetched.
     */
    private Mono<FocusCategoryResponse> enrichSingleFocusCategoryWithData(FocusCategoryEntity focusCategory, ViewerContext viewerContext){
        UUID viewerId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();
        boolean isVerified = viewerContext.isVerified();

        return Mono.zip(

                categoryRepository.findCategoryProjectionById(
                        focusCategory.getCategoryId(),  viewerId, isAdmin, isModeratorOrAdmin, isVerified
                ).defaultIfEmpty(CategoryProjection.EMPTY),

                threadRepository.countActiveThreadsByCategory(focusCategory.getCategoryId(), viewerId, isAdmin, isModeratorOrAdmin, isVerified)

        ).map(tuple-> {
            CategoryProjection category = tuple.getT1();
            Long threadCount = tuple.getT2();

            CategoryDetails categoryDetails = category.id() != null ? category.toCategoryDetailsWithParent() : CategoryDetails.defaultCategory();

            return mapResponseWithData(focusCategory, categoryDetails, threadCount);
        });
    }
    /**
     * Enriches a list of focus categories with category details and thread counts using batch fetching.
     * Uses batch fetching to avoid N+1 queries.
     */
    private Mono<List<FocusCategoryResponse>> enrichFocusCategoriesWithBatchData(
        List<FocusCategoryEntity> focusCategories,
        ViewerContext viewerContext
    ){
        if(focusCategories.isEmpty()){
            return Mono.just(List.of());
        }

        UUID viewerId = null;
        boolean isAdmin = false;
        boolean isModeratorOrAdmin = false;
        boolean isVerified = false;

        if(viewerContext != null && viewerContext.getUserId() != null){
            try{
                viewerId = UUID.fromString(viewerContext.getUserId());
                isAdmin = viewerContext.isAdmin();
                isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();
                isVerified = viewerContext.isVerified();
            } catch (IllegalArgumentException e){
                log.error("Failed to parse viewer keycloak UUID string from context: {}", viewerContext.getUserId());
            }
        }

        List<UUID> categoryIds = focusCategories.stream()
                .map(FocusCategoryEntity::getCategoryId)
                .distinct()
                .toList();

        // Batch fetch categories
        Mono<Map<UUID, CategoryProjection>> categoriesMap = categoryRepository
                .findCategoryProjectionsByIds(
                        categoryIds, viewerId, isAdmin, isModeratorOrAdmin, isVerified
                )
                .collectMap(CategoryProjection::id)
                .defaultIfEmpty(new HashMap<>());

        // Batch fetch thread counts
        Mono<Map<UUID, Long>> threadCountMap = threadRepository
                .findVisibleThreadCountsByCategoryIds(categoryIds, viewerId, isAdmin, isModeratorOrAdmin, isVerified)
                .collectMap(ThreadCountRecord::category_id, ThreadCountRecord::count)
                .defaultIfEmpty(new HashMap<>());


        return Mono.zip(categoriesMap, threadCountMap)
                .map(tuple -> {
                    Map<UUID, CategoryProjection> categories = tuple.getT1();
                    Map<UUID, Long> threadCounts = tuple.getT2();

                    return focusCategories.stream()
                            .map(focusCategory -> {
                                CategoryProjection category = categories.getOrDefault(focusCategory.getCategoryId(), null);

                                Long threadCount = threadCounts.getOrDefault(focusCategory.getCategoryId(), 0L);

                                CategoryDetails categoryDetails = category != null ? category.toMinimalCategoryDetails() : CategoryDetails.defaultCategory();

                                return mapResponseWithData(focusCategory, categoryDetails, threadCount);
                            })
                            .toList();
                });

    }

    private FocusCategoryResponse mapResponseWithData(
            FocusCategoryEntity focusCategory,
            CategoryDetails category,
            Long threadCount
    ){
        return FocusCategoryResponse.builder()
                .id(focusCategory.getId())
                .notificationEnabled(focusCategory.getNotificationEnabled())
                .focusedAt(focusCategory.getCreatedAt())
                .category(category)
                .threadCount(threadCount.intValue())
                .build();
    }

    private List<SortOption> getFocusCategorySortOptions(){
        return Arrays.stream(FocusCategorySortField.values())
                .map(FocusCategorySortField::toSortOption)
                .toList();
    }

}
