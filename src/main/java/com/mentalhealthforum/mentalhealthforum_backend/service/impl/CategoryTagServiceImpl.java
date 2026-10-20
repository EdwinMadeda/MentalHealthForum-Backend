package com.mentalhealthforum.mentalhealthforum_backend.service.impl;

import com.mentalhealthforum.mentalhealthforum_backend.dto.PaginatedResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.ViewerContext;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.UserProjection;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserDetails;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.FilterMetadata;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.SortOption;
import com.mentalhealthforum.mentalhealthforum_backend.dto.forumCategoriesHierarchicalAndTagged.*;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ErrorCode;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ModerationAction;
import com.mentalhealthforum.mentalhealthforum_backend.enums.listings.TagSortField;
import com.mentalhealthforum.mentalhealthforum_backend.exception.error.ApiException;
import com.mentalhealthforum.mentalhealthforum_backend.exception.error.InvalidPaginationException;
import com.mentalhealthforum.mentalhealthforum_backend.model.CategoryTagAssignmentEntity;
import com.mentalhealthforum.mentalhealthforum_backend.model.CategoryTagEntity;
import com.mentalhealthforum.mentalhealthforum_backend.model.CategoryEntity;
import com.mentalhealthforum.mentalhealthforum_backend.repository.AppUserRepository;
import com.mentalhealthforum.mentalhealthforum_backend.repository.CategoryTagAssignmentRepository;
import com.mentalhealthforum.mentalhealthforum_backend.repository.CategoryTagRepository;
import com.mentalhealthforum.mentalhealthforum_backend.repository.CategoryRepository;
import com.mentalhealthforum.mentalhealthforum_backend.service.CategoryTagService;
import com.mentalhealthforum.mentalhealthforum_backend.utils.NormalizeUtils;
import com.mentalhealthforum.mentalhealthforum_backend.utils.SlugsUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.*;
import java.util.function.Function;


@Service
public class CategoryTagServiceImpl implements CategoryTagService {

    private static final Logger log = LoggerFactory.getLogger(CategoryTagServiceImpl.class);

    // ==================== CONSTANTS ====================
    private static final int MAX_TAGS_PER_CATEGORY = 3;

    private final TransactionalOperator transactionalOperator;
    private final CategoryTagRepository categoryTagRepository;
    private final CategoryTagAssignmentRepository categoryTagAssignmentRepository;
    private final CategoryRepository categoryRepository;
    private final AppUserRepository appUserRepository;

    public CategoryTagServiceImpl(
            TransactionalOperator transactionalOperator,
            CategoryTagRepository categoryTagRepository,
            CategoryTagAssignmentRepository categoryTagAssignmentRepository,
            CategoryRepository categoryRepository,
            AppUserRepository appUserRepository) {
        this.transactionalOperator = transactionalOperator;
        this.categoryTagRepository = categoryTagRepository;
        this.categoryTagAssignmentRepository = categoryTagAssignmentRepository;
        this.categoryRepository = categoryRepository;
        this.appUserRepository = appUserRepository;
    }

    @Override
    public Mono<CategoryTagResponse> createTag(CategoryTagRequest request, ViewerContext viewerContext){

        return ModerationAction.CATEGORY_TAG_CREATED.checkPermission(viewerContext)
                .then(doCreateTag(request, viewerContext));

    }

    private Mono<CategoryTagResponse> doCreateTag(CategoryTagRequest request, ViewerContext viewerContext) {
        UUID userId = UUID.fromString(viewerContext.getUserId());

        return validateAndNormalizeTag(request.name())
                .flatMap(validated -> validateTagNotExists(validated.name, validated.slug)
                        .then(createTagEntity(validated.name, validated.slug, request.description(), userId)))
                .flatMap(tag -> enrichSingleTagWithData(tag, viewerContext))
                .as(transactionalOperator::transactional);
    }


    @Override
    public Mono<CategoryTagResponse> updateTag(UUID tagId, CategoryTagRequest request, ViewerContext viewerContext){

        return ModerationAction.CATEGORY_TAG_UPDATED.checkPermission(viewerContext)
                .then(doUpdateTag(tagId, request, viewerContext));

    }

    private Mono<CategoryTagResponse> doUpdateTag(UUID tagId, CategoryTagRequest request, ViewerContext viewerContext) {
        return categoryTagRepository.findById(tagId)
                .switchIfEmpty(Mono.error(new ApiException("Tag not found", ErrorCode.RESOURCE_NOT_FOUND)))
                .flatMap(existingTag -> validateAndNormalizeTag(request.name())
                        .flatMap(validated -> {
                            String normalizedName = validated.name;
                            String newSlug = validated.slug;

                            if(!normalizedName.equals(existingTag.getName())){
                                return validateTagNotExists(normalizedName, newSlug)
                                        .then(updateTagEntity(existingTag, normalizedName, newSlug, request.description()));
                            }

                            return updateTagEntity(existingTag, existingTag.getName(), existingTag.getSlug(), request.description());
                        }))
                .flatMap(tag -> enrichSingleTagWithData(tag, viewerContext))
                .as(transactionalOperator::transactional);
    }

    @Override
    public Mono<Void> deleteTags(DeleteTagRequest request, ViewerContext viewerContext){

        return ModerationAction.CATEGORY_TAG_DELETED.checkPermission(viewerContext)
                .then(doDeleteTag(request.tagIds()));

    }

    private Mono<Void> doDeleteTag(List<UUID> tagIds) {

        if (tagIds == null || tagIds.isEmpty()) {
            return Mono.empty();
        }

        if (tagIds.size() > 20) {
            return Mono.error(new ApiException("Cannot delete more than 20 tags at once", ErrorCode.VALIDATION_FAILED));
        }

        return Flux.fromIterable(tagIds)
                .flatMap(tagId -> categoryTagRepository.findById(tagId)
                        .switchIfEmpty(Mono.error(new ApiException("Tag not found", ErrorCode.RESOURCE_NOT_FOUND)))
                )
                .flatMap(categoryTagRepository::delete)
                .then()
                .as(transactionalOperator::transactional);
    }

    @Override
    public Mono<CategoryTagResponse> getTagById(UUID tagId, ViewerContext viewerContext){
        return categoryTagRepository.findById(tagId)
                .switchIfEmpty(Mono.error(new ApiException("Tag not found", ErrorCode.RESOURCE_NOT_FOUND)))
                .flatMap(tag -> enrichSingleTagWithData(tag, viewerContext));
    }

    @Override
    public Mono<CategoryTagResponse> getTagByName(String name, ViewerContext viewerContext){
        String normalizedName = NormalizeUtils.normalizeTag(name);
        return categoryTagRepository.findByName(name)
                .switchIfEmpty(Mono.error(new ApiException("Tag not found", ErrorCode.RESOURCE_NOT_FOUND)))
                .flatMap(tag -> enrichSingleTagWithData(tag, viewerContext));
    }

    @Override
    public Mono<CategoryTagResponse> getTagBySlug(String slug, ViewerContext viewerContext){
        return categoryTagRepository.findBySlug(slug)
                .switchIfEmpty(Mono.error(new ApiException("Tag not found", ErrorCode.RESOURCE_NOT_FOUND)))
                .flatMap(tag -> enrichSingleTagWithData(tag, viewerContext));
    }

    @Override
    public Mono<PaginatedResponse<CategoryTagResponse>> getAllTags(int page, int size, String search, TagSortField sortBy, String sortDirection, ViewerContext viewerContext){
        if(page < 0 || size <= 0){
            throw new InvalidPaginationException();
        }

        int offset = page * size;
        String effectiveSearch = (search == null || search.isBlank()) ? null : search.trim();

        TagSortField sortByField = sortBy != null? sortBy : TagSortField.DEFAULT;
        String effectiveSortDirection = sortByField.determineSortDirection(sortDirection);

        return categoryTagRepository.searchTags(
                    effectiveSearch,
                    sortByField.getValue(), effectiveSortDirection,
                    size, offset
                )
                .collectList()
                .zipWith(categoryTagRepository.countSearchTags(effectiveSearch))
                .flatMap(tuple -> {
                    List<CategoryTagEntity> tags = tuple.getT1();
                    long totalCount = tuple.getT2();

                    FilterMetadata<Object> filters = FilterMetadata.builder()
                            .sortOptions(getTagSortOptions())
                            .build();

                    if(tags.isEmpty()){
                        return Mono.just(new PaginatedResponse<>(List.of(), page, size, totalCount, filters));
                    }

                    return enrichTagsWithBatchData(tags, viewerContext)
                            .map(enriched ->
                                    new PaginatedResponse<>(enriched, page, size, totalCount, filters)
                            );

                });

    }

    // ==================== CATEGORY-TAG ASSIGNMENTS ====================

    @Override
    public Mono<CategoryTagAssignmentResponse> assignTagToCategory(UUID categoryId, UUID tagId, ViewerContext viewerContext){

        return ModerationAction.CATEGORY_TAG_ASSIGNED.checkPermission(viewerContext)
                .then(doAssignTagToCategory(categoryId, tagId, viewerContext));

    }

    private Mono<CategoryTagAssignmentResponse> doAssignTagToCategory(UUID categoryId, UUID tagId, ViewerContext viewerContext) {
        UUID userId = UUID.fromString(viewerContext.getUserId());

        return validateCategoryExists(categoryId)
                .then(validateTagExists(tagId))
                .then(checkNotAlreadyAssigned(categoryId, tagId))
                .then(validateTagLimit(categoryId))
                .then(createAssignment(categoryId, tagId, userId))
                .flatMap(tagAssignment -> mapAssignmentToResponse(tagAssignment, viewerContext))
                .as(transactionalOperator::transactional);
    }

    @Override
    public Flux<CategoryTagAssignmentResponse> assignTagToCategories(AssignTagToCategories request, UUID tagId, ViewerContext viewerContext){

        return ModerationAction.CATEGORY_TAG_ASSIGNED.checkPermission(viewerContext)
                .thenMany(doAssignTagToCategories(request.categoryIds(), tagId, viewerContext));
    }

    private Flux<CategoryTagAssignmentResponse> doAssignTagToCategories(List<UUID> categoryIds, UUID tagId, ViewerContext viewerContext) {
        UUID userId = UUID.fromString(viewerContext.getUserId());

        if(categoryIds == null || categoryIds.isEmpty()){
            return Flux.empty();
        }

        if(categoryIds.size() > 20){
            return Flux.error(new ApiException("Cannot assign to more than 20 categories at once", ErrorCode.VALIDATION_FAILED));
        }

        // Validate tag exists
        return validateTagExists(tagId)
                .thenMany(Flux.fromIterable(categoryIds))
                .concatMap(categoryId -> {

                    // For each category, check if tag already assigned
                    return validateCategoryExists(categoryId)
                            .then(checkNotAlreadyAssigned(categoryId, tagId))
                            .then(validateTagLimit(categoryId))
                            .then(createAssignment(categoryId, tagId, userId))
                            .flatMap(tagAssignment -> mapAssignmentToResponse(tagAssignment, viewerContext));
                })
                .as(transactionalOperator::transactional);
    }

    @Override
    public Mono<Void> removeTagFromCategory(UUID categoryId, UUID tagId, ViewerContext viewerContext){

        return ModerationAction.CATEGORY_TAG_UNASSIGNED.checkPermission(viewerContext)
                .then(doRemoveTagFromCategory(categoryId, tagId));

    }

    private Mono<Void> doRemoveTagFromCategory(UUID categoryId, UUID tagId) {
        return Mono.zip(
                        validateCategoryExists(categoryId),
                        validateTagExists(tagId),
                        validateAssignmentExists(categoryId, tagId)
                ).then(categoryTagAssignmentRepository.deleteByCategoryIdAndTagId(categoryId, tagId))
                .as(transactionalOperator::transactional);
    }


    @Override
    public Flux<CategoryTagAssignmentResponse> removeTagFromCategories(RemoveTagFromCategories request, UUID tagId, ViewerContext viewerContext){

        return ModerationAction.CATEGORY_TAG_UNASSIGNED.checkPermission(viewerContext)
                .thenMany(doRemoveTagFromCategories(request.categoryIds(), tagId, viewerContext));
    }

    private Flux<CategoryTagAssignmentResponse> doRemoveTagFromCategories(List<UUID> categoryIds, UUID tagId, ViewerContext viewerContext) {

        if(categoryIds == null || categoryIds.isEmpty()){
            return Flux.empty();
        }

        if(categoryIds.size() > 20){
            return Flux.error(new ApiException("Cannot assign to more than 20 categories at once", ErrorCode.VALIDATION_FAILED));
        }

        // Validate tag exists
        return validateTagExists(tagId)
                .thenMany(Flux.fromIterable(categoryIds))
                .flatMap(categoryId -> {

                    // For each category, check if tag already assigned
                    return validateCategoryExists(categoryId)
                            .then(validateAssignmentExists(categoryId, tagId))
                            .thenMany(categoryTagAssignmentRepository.findByCategoryIdAndTagId(categoryId, tagId))
                            .flatMap(tagAssignment -> mapAssignmentToResponse(tagAssignment, viewerContext))
                            .flatMap(response -> {
                                return categoryTagAssignmentRepository.deleteByCategoryIdAndTagId(categoryId, tagId)
                                        .then(Mono.just(response));
                            });
                })
                .as(transactionalOperator::transactional);
    }

    @Override
    public Mono<Void> deleteAllTagAssignmentsForCategory(UUID categoryId, ViewerContext viewerContext){
        return ModerationAction.CATEGORY_TAG_UNASSIGNED.checkPermission(viewerContext)
                .then(categoryTagAssignmentRepository.deleteByCategoryId(categoryId))
                .as(transactionalOperator::transactional);
    }

    @Override
    public Flux<CategoryTagResponse> getEnrichedTagsForCategory(UUID categoryId, ViewerContext viewerContext){
        return categoryTagRepository.findByCategoryId(categoryId)
                .flatMap(tag -> enrichSingleTagWithData(tag, viewerContext));
    }

    @Override
    public Flux<CategoryTagAssignmentResponse> getAssignmentsForCategory(UUID categoryId, ViewerContext viewerContext){
        return categoryTagAssignmentRepository.findByCategoryId(categoryId)
                .flatMap(tagAssignment -> mapAssignmentToResponse(tagAssignment, viewerContext));
    }

    @Override
    public Mono<Void> addTagsToCategory(CategoryEntity category, List<UUID> tagIds, ViewerContext viewerContext) {

        return validateTagIds(tagIds)
                .then(Flux.fromIterable(tagIds)
                        .flatMap(tagId -> assignTagToCategory(category.getId(), tagId, viewerContext))
                        .then());
    }

    @Override
    public Mono<Void> syncCategoryTags(UUID categoryId, List<UUID> newTagIds, ViewerContext viewerContext) {

        // Get current tags for this category
        return validateTagIds(newTagIds)
                .then(getEnrichedTagsForCategory(categoryId, viewerContext)
                        .collectList()
                        .flatMap(existingTags -> {
                            // Tags to remove: IDs not in new list
                            List<CategoryTagResponse> toRemove = existingTags.stream()
                                    .filter(existing -> !newTagIds.contains(existing.getId()))
                                    .toList();

                            List<UUID> toAdd = newTagIds.stream()
                                    .filter(newId -> existingTags.stream()
                                            .noneMatch(existing -> existing.getId().equals(newId)))
                                    .toList();

                            // Validate all tag IDs exist
                            return Flux.fromIterable(newTagIds)
                                    .flatMap(this::validateTagExists)
                                    .then()
                                    .thenMany(Flux.fromIterable(toRemove))
                                    .flatMap(tag -> removeTagFromCategory(categoryId, tag.getId(), viewerContext))
                                    .then()
                                    .thenMany(Flux.fromIterable(toAdd))
                                    .flatMap(tagId -> assignTagToCategory(categoryId, tagId, viewerContext))
                                    .then();
                        }));
    }


    // ==================== PRIVATE HELPERS ====================

    private Mono<ValidatedTagData> validateAndNormalizeTag(String name){
        // Normalize tag name
        String normalizedName = NormalizeUtils.normalizeTag(name);
        if(normalizedName.isEmpty()){
            return Mono.error(new ApiException(
                    "Tag name contains no valid characters",
                    ErrorCode.VALIDATION_FAILED
            ));
        }

        // Generate slug from normalized name
        String baseSlug = SlugsUtil.generateSlug(normalizedName);
        if(baseSlug.isEmpty()){
            return Mono.error(new ApiException(
                    "Could not generate slug from tag name",
                    ErrorCode.INVALID_SLUG_GENERATION
            ));
        }

        return generateUniqueSlug(baseSlug)
                .map(uniqueSlug -> new ValidatedTagData(normalizedName, uniqueSlug));
    }

    private record ValidatedTagData(String name, String slug){};

    private Mono<String> generateUniqueSlug(String baseSlug){
        Function<String, Mono<Boolean>> existsCheck = categoryTagRepository::existsBySlug;
        return SlugsUtil.generateUniqueSlugReactive(baseSlug, existsCheck);
    }


    private Mono<Void> validateTagNotExists(String name, String slug) {
        return Mono.zip(
                categoryTagRepository.existsByName(name),
                categoryTagRepository.existsBySlug(slug)
        ).flatMap(tuple -> {
            if(tuple.getT1()){
                return Mono.error(new ApiException(
                        "Tag with name '" + name + "' already exists",
                        ErrorCode.VALIDATION_FAILED
                ));
            }
            if(tuple.getT2()){
                return Mono.error(new ApiException(
                        "Tag with '" + slug + "' already exists",
                        ErrorCode.VALIDATION_FAILED
                ));
            }
            return Mono.empty();
        });
    }

    private Mono<CategoryTagEntity> createTagEntity(String normalizedName, String slug, String description, UUID userId){
        CategoryTagEntity tag = CategoryTagEntity.builder()
                .name(normalizedName)
                .slug(slug)
                .description(description)
                .createdBy(userId)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
        return categoryTagRepository.save(tag);
    }

    private Mono<CategoryTagEntity> updateTagEntity(CategoryTagEntity existingTag, String name, String slug, String description){
        existingTag.setName(name);
        existingTag.setSlug(slug);
        existingTag.setDescription(description);
        existingTag.setUpdatedAt(Instant.now());
        return categoryTagRepository.save(existingTag);
    }

    private Mono<Void> validateCategoryExists(UUID categoryId) {
        return categoryRepository.findById(categoryId)
                .switchIfEmpty(Mono.error(new ApiException("Category not found", ErrorCode.RESOURCE_NOT_FOUND)))
                .then();
    }

    private Mono<Void> validateTagExists(UUID tagId){
        return categoryTagRepository.findById(tagId)
                .switchIfEmpty(Mono.error(new ApiException("Tag not found", ErrorCode.RESOURCE_NOT_FOUND)))
                .then();

    }

    private Mono<Void> checkNotAlreadyAssigned(UUID categoryId, UUID tagId){
        return categoryTagAssignmentRepository.existsByCategoryIdAndTagId(categoryId, tagId)
                .flatMap(exists -> {
                    if(exists){
                        return Mono.error(new ApiException("Tag already assigned to this category", ErrorCode.VALIDATION_FAILED));
                    }
                    return Mono.empty();
                });
    }

    private Mono<Void> validateAssignmentExists(UUID categoryId, UUID tagId) {
        return categoryTagAssignmentRepository.existsByCategoryIdAndTagId(categoryId, tagId)
                .flatMap(exists -> {
                    if(!exists){
                        return Mono.error(new ApiException("Tag not assigned to this category", ErrorCode.VALIDATION_FAILED));
                    }
                    return Mono.empty();
                });
    }

    private Mono<Void> validateTagLimit(UUID categoryId){
        return categoryTagAssignmentRepository.countByCategoryId(categoryId)
                .flatMap(currentCount -> {
                    if(currentCount> MAX_TAGS_PER_CATEGORY){
                        return Mono.error(new ApiException(
                                String.format("Cannot add tag. Category already has %d tags (maximum %d)",
                                        MAX_TAGS_PER_CATEGORY, currentCount),
                                ErrorCode.VALIDATION_FAILED
                        ));
                    }
                    return Mono.empty();
                });
    }

    private Mono<Void> validateTagIds(List <UUID> tagIds){
        if (tagIds == null || tagIds.isEmpty()) {
            return Mono.empty();
        }

        if (tagIds.size() > 3) {
            return Mono.error(new ApiException(
                    String.format("Cannot assign more than %d tags at once", MAX_TAGS_PER_CATEGORY),
                    ErrorCode.VALIDATION_FAILED));
        }
        return Mono.empty();
    }

    private Mono<CategoryTagAssignmentEntity> createAssignment(UUID categoryId, UUID tagId, UUID userId){
        CategoryTagAssignmentEntity assignment = CategoryTagAssignmentEntity.builder()
                .categoryId(categoryId)
                .tagId(tagId)
                .assignedBy(userId)
                .assignedAt(Instant.now())
                .build();
        return categoryTagAssignmentRepository.save(assignment);
    }

    private Mono<CategoryTagAssignmentResponse> mapAssignmentToResponse(CategoryTagAssignmentEntity assignment, ViewerContext viewerContext){

        UUID viewerId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();
        boolean isVerified = viewerContext.isVerified();

        return Mono.zip(

                categoryRepository.findCategoryProjectionById(
                        assignment.getCategoryId(), viewerId, isAdmin, isModeratorOrAdmin, isVerified
                ).defaultIfEmpty(CategoryProjection.EMPTY),

                categoryTagRepository.findById(assignment.getTagId()),

                appUserRepository.findUserProjectionByKeycloakId(
                        assignment.getAssignedBy(), viewerId, isAdmin, isModeratorOrAdmin
                ).defaultIfEmpty(UserProjection.EMPTY)

        ).map(tuple -> {
            CategoryProjection category = tuple.getT1();
            CategoryTagEntity tag = tuple.getT2();
            UserProjection assignedBy = tuple.getT3();


            CategoryDetails categoryDetails = category.id() != null ? category.toMinimalCategoryDetails() : CategoryDetails.defaultCategory();

            CategoryTagDetails categoryTagDetails = tag.toCategoryTagDetails();

            UserDetails assignedByDetails = assignedBy.keycloak_id() != null ? assignedBy.toMinimalUserDetails(viewerContext) : UserDetails.defaultUser();

            return CategoryTagAssignmentResponse.builder()
                    .category(categoryDetails)
                    .tag(categoryTagDetails)
                    .assignedBy(assignedByDetails)
                    .assignedAt(assignment.getAssignedAt())
                    .build();
        });
    }


    /**
     * Enriches a single category tag..
     */
    private Mono<CategoryTagResponse> enrichSingleTagWithData(CategoryTagEntity tag, ViewerContext viewerContext){

        UUID viewerId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();

        return Mono.zip(

                appUserRepository.findUserProjectionByKeycloakId(
                        tag.getCreatedBy(), viewerId, isAdmin, isModeratorOrAdmin
                ).defaultIfEmpty(UserProjection.EMPTY),

                categoryTagRepository.countByTagId(tag.getId())

        ).map(tuple -> {
            UserProjection creator = tuple.getT1();
            Long usage = tuple.getT2();

            UserDetails creatorDetails = creator.keycloak_id() != null ? creator.toMinimalUserDetails(viewerContext) : UserDetails.defaultUser();

            return mapToResponseWithData(tag, creatorDetails, usage);
        });
    }

    /**
     * Enriches a list of tags with usage counts and creator details using batch fetching.
     * Uses batch fetching to avoid N+1 queries.
     */
    private Mono<List<CategoryTagResponse>> enrichTagsWithBatchData(
        List<CategoryTagEntity> tags,
        ViewerContext viewerContext
    ){
        if(tags.isEmpty()){
            return Mono.just(List.of());
        }

        UUID viewerId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();

        List<UUID> tagIds = tags.stream()
                .map(CategoryTagEntity::getId)
                .toList();

        List<UUID> creatorsIds = tags.stream()
                .map(CategoryTagEntity::getCreatedBy)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        // Batch fetch usage counts
        Mono<Map<UUID, Long>> usageCountMap = tagIds.isEmpty()
                ? Mono.just(Map.of())
                : categoryTagAssignmentRepository
                    .findUsageCountForTags(tagIds)
                    .collectMap(TagUsageRecord::tag_id, TagUsageRecord::count)
                  .defaultIfEmpty(Map.of());

        // Batch fetch creator details
        Mono<Map<UUID, UserProjection>> creatorDetailsMap = creatorsIds.isEmpty()
                ? Mono.just(Map.of())
                : appUserRepository
                    .findUserProjectionsByKeycloakIds(creatorsIds, viewerId, isAdmin, isModeratorOrAdmin)
                    .collectMap(UserProjection::keycloak_id);


        return Mono.zip(usageCountMap, creatorDetailsMap)
                .map(tuple ->{
                    Map<UUID, Long> usageCounts = tuple.getT1();
                    Map<UUID, UserProjection> creators = tuple.getT2();

                    return tags.stream()
                            .map(tag -> {
                                Long usage = usageCounts.getOrDefault(tag.getId(), 0L);

                                UserProjection creator = creators.getOrDefault(tag.getCreatedBy(), null);


                                UserDetails creatorDetails = creator != null? creator.toMinimalUserDetails(viewerContext) : UserDetails.defaultUser();

                                return mapToResponseWithData(tag, creatorDetails, usage);
                            })
                            .toList();
                });
    }


    private CategoryTagResponse mapToResponseWithData(
        CategoryTagEntity tag,
        UserDetails creator,
        Long usage
    ){
        return CategoryTagResponse.builder()
                .id(tag.getId())
                .name(tag.getName())
                .slug(tag.getSlug())
                .description(tag.getDescription())
                .createdBy(creator)
                .usage(usage.intValue())
                .createdAt(tag.getCreatedAt())
                .updatedAt(tag.getUpdatedAt())
                .build();
    }

    private List<SortOption> getTagSortOptions() {
        return Arrays.stream(TagSortField.values())
                .map(TagSortField::toSortOption)
                .toList();
    }

}
