package com.mentalhealthforum.mentalhealthforum_backend.repository;

import com.mentalhealthforum.mentalhealthforum_backend.dto.forumCategoriesHierarchicalAndTagged.CategoryProjection;
import com.mentalhealthforum.mentalhealthforum_backend.dto.forumCategoriesHierarchicalAndTagged.CategoryVisibilityRecord;
import com.mentalhealthforum.mentalhealthforum_backend.model.CategoryEntity;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface CategoryRepository extends R2dbcRepository<CategoryEntity, UUID> {
    // ==================== BASIC QUERIES ====================

    Mono<CategoryEntity> findBySlug(String slug);

    Mono<Boolean> existsByName(String name);

    Mono<Boolean> existsBySlug(String slug);

    @Query("""
        SELECT CASE WHEN COUNT(*) > 0 THEN true ELSE false END
        FROM forum_categories
        WHERE slug = :slug
        AND id != :excludedCategoryId
    """)
    Mono<Boolean> existsBySlugAndIdNot(@Param("slug") String slug, @Param("excludedCategoryId") UUID excludedCategoryId);


    // ==================== ACTIVE / INACTIVE ====================

    Flux<CategoryEntity> findByIsActiveTrueOrderBySortOrderAsc();

    Flux<CategoryEntity> findByIsActiveFalse();

    Mono<Long> countByIsActiveFalse();

    @Query("""
        SELECT c.* FROM forum_categories c
        WHERE c.is_active = false
        AND c.created_at < :cutoffDate
        ORDER BY c.created_at ASC
    """)
    Flux<CategoryEntity> findInactiveCategoriesOlderThan(@Param("cutoffDate") Instant cutoffDate);

    // ==================== HIERARCHY ====================

    @Query("""
        SELECT c.* FROM forum_categories c
        WHERE  c.parent_category_id IS NULL
        AND category_is_visible(c.id, :viewerId, :isAdmin, :isModeratorOrAdmin, :isVerified)
        ORDER BY c.sort_order ASC
    """)
    Flux<CategoryEntity> findRootCategoriesWithVisibility(
            @Param("viewerId") UUID viewerId,
            @Param("isAdmin") boolean isAdmin,
            @Param("isModeratorOrAdmin") boolean isModeratorOrAdmin,
            @Param("isVerified") boolean isVerified
    );

    @Query("""
        SELECT c.* FROM forum_categories c
        WHERE c.parent_category_id = :parentId
        AND c.is_active = TRUE
        ORDER BY c.sort_order ASC
    """)
    Flux<CategoryEntity> findChildCategoriesForAdmin(
            @Param("parentId") UUID parentId
    );

    @Query("""
        SELECT c.* FROM forum_categories c
        WHERE c.parent_category_id = :parentId
        AND category_is_visible(c.id, :viewerId, :isAdmin, :isModeratorOrAdmin, :isVerified)
        ORDER BY c.sort_order ASC
    """)
    Flux<CategoryEntity> findChildCategoriesWithVisibility(
            @Param("parentId") UUID parentId,
            @Param("viewerId") UUID viewerId,
            @Param("isAdmin") boolean isAdmin,
            @Param("isModeratorOrAdmin") boolean isModeratorOrAdmin,
            @Param("isVerified") boolean isVerified
    );

    // ==================== TAG-BASED QUERIES ====================
    @Query("""
        SELECT c.* FROM forum_categories c
        INNER JOIN category_tags ct ON c.id = ct.category_id
        WHERE ct.tagName = :tagName
        AND c.is_active = true
        ORDER BY c.sort_order ASC
    """)

    Flux<CategoryEntity> findCategoriesByTag(@Param("tagName") String tagName);

    // ==================== PAGINATED QUERIES ====================

    @Query("""
        SELECT c.* FROM forum_categories c
            WHERE (:parentCategoryId IS NULL OR c.parent_category_id = :parentCategoryId)
            AND (:isParent IS NULL OR
                    (:isParent = true AND c.parent_category_id IS NULL) OR
                    (:isParent = false AND c.parent_category_id IS NOT NULL))

            -- Search: FTS + Trigram (User existing GIN index)
            AND (:search IS NULL
    
                OR to_tsvector('public.english_unaccent', coalesce(c.name, '') || ' ' || coalesce(c.description, ''))
                    @@ websearch_to_tsquery('public.english_unaccent', :search)

                OR public.unaccent_immutable(c.name) % public.unaccent_immutable(:search)
                OR public.unaccent_immutable(c.description) % public.unaccent_immutable(:search)
            )
    
            AND (:isActive IS NULL OR c.is_active = :isActive)
    
            AND category_is_visible(c.id, :viewerId, :isAdmin, :isModeratorOrAdmin, :isVerified)
    
            -- Tag filter using centralised tags
            AND (:tagId IS NULL OR EXISTS (
                SELECT 1 FROM category_tag_assignments a
                WHERE a.category_id = c.id AND a.tag_id = :tagId
            ))
    
            -- Focused filter
            AND (:isFocused IS NULL OR
                (:isFocused = true AND EXISTS (
                    SELECT 1 FROM focus_categories fc
                    WHERE fc.category_id = c.id AND fc.user_id = :viewerId
                )) OR
                (:isFocused = false AND NOT EXISTS (
                    SELECT 1 FROM focus_categories fc
                    WHERE fc.category_id = c.id AND fc.user_id = :viewerId
                ))
        )
    
        ORDER BY
            CASE :sortDirection
                WHEN 'DESC' THEN
                    CASE :sortBy
                        WHEN 'sort_order' THEN LPAD(c.sort_order::text, 10, '0')
                        WHEN 'name' THEN c.name
                        WHEN 'created_at' THEN c.created_at::text
                        ELSE LPAD(c.sort_order::text, 10, '0')
                    END
                ELSE NULL
            END DESC NULLS LAST,
    
            CASE :sortDirection
                WHEN 'ASC' THEN
                    CASE :sortBy
                        WHEN 'sort_order' THEN LPAD(c.sort_order::text, 10, '0')
                        WHEN 'name' THEN c.name
                        WHEN 'created_at' THEN c.created_at::text
                        ELSE LPAD(c.sort_order::text, 10, '0')
                    END
                ELSE NULL
            END ASC NULLS FIRST
        LIMIT :limit OFFSET :offset
    """)
    Flux<CategoryEntity> findAllCategoriesPaginated(
            @Param("viewerId") UUID viewerId,
            @Param("isAdmin") boolean isAdmin,
            @Param("isModeratorOrAdmin") boolean isModeratorOrAdmin,
            @Param("isVerified") boolean isVerified,
            @Param("tagId") UUID tagId,
            @Param("parentCategoryId") UUID parentCategoryId,
            @Param("isParent") Boolean isParent,
            @Param("isActive") Boolean isActive,
            @Param("isFocused") Boolean isFocused,
            @Param("search") String search,
            @Param("sortBy") String sortBy,
            @Param("sortDirection") String sortDirection,
            @Param("limit") int limit,
            @Param("offset") int offset
    );

    @Query("""
        SELECT COUNT(*) FROM forum_categories c
        WHERE (:parentCategoryId IS NULL OR c.parent_category_id = :parentCategoryId)
        AND (:isParent IS NULL OR
                (:isParent = true AND c.parent_category_id IS NULL) OR
                (:isParent = false AND c.parent_category_id IS NOT NULL))

        AND (:search IS NULL

            OR to_tsvector('public.english_unaccent', coalesce(c.name, '') || ' ' || coalesce(c.description, ''))
                @@ websearch_to_tsquery('public.english_unaccent', :search)

            OR public.unaccent_immutable(c.name) % public.unaccent_immutable(:search)
            OR public.unaccent_immutable(c.description) % public.unaccent_immutable(:search)
        )

        AND (:isActive IS NULL OR c.is_active = :isActive)
    
        AND category_is_visible(c.id, :viewerId, :isAdmin, :isModeratorOrAdmin, :isVerified)
    
        -- Tag filter using centralised tags
        AND (:tagId IS NULL OR EXISTS (
            SELECT 1 FROM category_tag_assignments a
            WHERE a.category_id = c.id AND a.tag_id = :tagId
        ))
    
        -- Focused filter
        AND (:isFocused IS NULL OR
            (:isFocused = true AND EXISTS (
                SELECT 1 FROM focus_categories fc
                WHERE fc.category_id = c.id AND fc.user_id = :viewerId
            )) OR
            (:isFocused = false AND NOT EXISTS (
                SELECT 1 FROM focus_categories fc
                WHERE fc.category_id = c.id AND fc.user_id = :viewerId
            ))
            )
    """)
    Mono<Long> countAllCategoriesWithFilters(
            @Param("viewerId") UUID viewerId,
            @Param("isAdmin") boolean isAdmin,
            @Param("isModeratorOrAdmin") boolean isModeratorOrAdmin,
            @Param("isVerified") boolean isVerified,
            @Param("tagId") UUID tagId,
            @Param("parentCategoryId") UUID parentCategoryId,
            @Param("isParent") Boolean isParent,
            @Param("isActive") Boolean isActive,
            @Param("isFocused") Boolean isFocused,
            @Param("search") String search

    );


    /**
     * Batch fetch categories by IDs
     */
    @Query("SELECT * FROM forum_categories WHERE id IN (:ids)")
    Flux<CategoryEntity> findCategoriesByIds(@Param("ids") List<UUID> ids);

    @Query("""
        SELECT c.id AS category_id,
            category_is_visible(c.id, :viewerId, :isAdmin, :isModeratorOrAdmin, :isVerified) AS visible
            FROM forum_categories c
            WHERE c.id IN (:categoryIds)
    """)
    Flux<CategoryVisibilityRecord> checkCategoryVisibilityBatch(
            @Param("categoryIds") List<UUID> categoryIds,
            @Param("viewerId") UUID viewerId,
            @Param("isAdmin") boolean isAdmin,
            @Param("isModeratorOrAdmin") boolean isModeratorOrAdmin,
            @Param("isVerified") boolean isVerified
    );

    @Query("SELECT category_is_visible(:id, :viewerId, :isAdmin, :isModeratorOrAdmin, :isVerified)")
    Mono<Boolean> isCategoryVisible(
            @Param("id") UUID id,
            @Param("viewerId") UUID viewerId,
            @Param("isAdmin") boolean isAdmin,
            @Param("isModeratorOrAdmin") boolean isModeratorOrAdmin,
            @Param("isVerified") boolean isVerified
    );

    @Query("""
            SELECT c.id,
                   c.name,
                   c.slug,
                   c.description,
                   c.color_theme,
                   c.content_warning_type,
                   category_is_visible(c.id, :viewerId, :isAdmin, :isModeratorOrAdmin, :isVerified) AS can_view,
            
                   p.id AS parent_id,
                   p.name AS parent_name,
                   p.slug AS parent_slug,
                   p.color_theme AS parent_color_theme
            
            FROM forum_categories c
            LEFT JOIN forum_categories p ON c.parent_category_id = p.id
            WHERE c.id = :categoryId
            """)
    Mono<CategoryProjection> findCategoryProjectionById(
         @Param("categoryId") UUID categoryId,
         @Param("viewerId") UUID viewerId,
         @Param("isAdmin") boolean isAdmin,
         @Param("isModeratorOrAdmin") boolean isModeratorOrAdmin,
         @Param("isVerified") boolean isVerified
    );

    @Query("""
            SELECT c.id,
                   c.name,
                   c.slug,
                   c.description,
                   c.color_theme,
                   c.content_warning_type,
                   category_is_visible(c.id, :viewerId, :isAdmin, :isModeratorOrAdmin, :isVerified) AS can_view,
            
                   p.id AS parent_id,
                   p.name AS parent_name,
                   p.slug AS parent_slug,
                   p.color_theme AS parent_color_theme
            
            FROM forum_categories c
            LEFT JOIN forum_categories p ON c.parent_category_id = p.id
            WHERE c.id IN (:categoryIds)
            """)
    Flux<CategoryProjection> findCategoryProjectionsByIds(
            @Param("categoryIds") List<UUID> categoryIds,
            @Param("viewerId") UUID viewerId,
            @Param("isAdmin") boolean isAdmin,
            @Param("isModeratorOrAdmin") boolean isModeratorOrAdmin,
            @Param("isVerified") boolean isVerified
    );

}
