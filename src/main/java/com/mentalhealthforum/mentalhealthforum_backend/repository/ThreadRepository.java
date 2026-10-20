package com.mentalhealthforum.mentalhealthforum_backend.repository;

import com.mentalhealthforum.mentalhealthforum_backend.dto.discovery.ThreadCountRecord;
import com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.ThreadProjection;
import com.mentalhealthforum.mentalhealthforum_backend.model.ThreadEntity;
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
public interface ThreadRepository extends R2dbcRepository<ThreadEntity, UUID> {
    // ==================== BASIC QUERIES ====================

    Flux<ThreadEntity> findByCreatorIdOrderByCreatedAtDesc(UUID creatorId);

    Mono<ThreadEntity> findByIdAndIsDeletedFalse(UUID threadId);

    // ==================== REFERENCE TABLES ====================
    @Query("""
        SELECT t.* FROM forum_threads t
        INNER JOIN forum_categories c ON t.category_id = c.id
        WHERE (:categoryId IS NULL OR category_id = :categoryId::uuid)
            AND (:creatorId IS NULL OR creator_id = :creatorId::uuid)
            AND (:threadType IS NULL OR thread_type = :threadType::thread_type_enum)
            AND (:threadStatus IS NULL OR thread_status = :threadStatus::thread_status_enum)
            AND (:isDeleted IS NULL OR is_deleted = :isDeleted)
            AND (:isFeatured IS NULL OR is_featured = :isFeatured)
            AND (:hasContentWarning IS NULL OR
                    (CASE WHEN :hasContentWarning = true
                     THEN t.content_warning_type != 'NONE'
                     ELSE t.content_warning_type = 'NONE' END))
        
            --Search: Hybrid: FTS + Trigram
            AND (:search IS NULL
                    OR to_tsvector('public.english_unaccent', coalesce(t.title, ''))
                        @@ websearch_to_tsquery('public.english_unaccent', :search)
                    OR public.unaccent_immutable(t.title) % public.unaccent_immutable(:search)
            )
        
            AND c.is_active = TRUE
        
            -- Bookmark filter using EXISTS
            AND (:isBookmarked IS NULL OR
                (:isBookmarked = true AND EXISTS (
                    SELECT 1 FROM thread_bookmarks b
                    WHERE b.thread_id = t.id AND b.user_id = :viewerId
                    )) OR
                (:isBookmarked = false AND NOT EXISTS (
                    SELECT 1 FROM thread_bookmarks b
                    WHERE b.thread_id = t.id AND b.user_id = :viewerId
                    ))
                )
        
            -- Watch filter using EXISTS
            AND (:isWatched IS NULL OR
                (:isWatched = true AND EXISTS (
                    SELECT 1 FROM watch_threads w
                    WHERE w.thread_id = t.id AND w.user_id = :viewerId
                    )) OR
                (:isWatched = false AND NOT EXISTS (
                    SELECT 1 FROM watch_threads w
                    WHERE w.thread_id = t.id AND w.user_id = :viewerId
                    ))
                )
        
            -- Category Tag filter
            AND (:categoryTagId IS NULL OR t.category_id IN (
                SELECT a.category_id
                FROM category_tag_assignments a
                WHERE a.tag_id = :categoryTagId
            ))
        
        ORDER BY
            is_sticky DESC,
            CASE :sortDirection
                WHEN 'DESC' THEN
                    CASE :sortBy
                        WHEN 'created_at' THEN t.created_at::text
                        WHEN 'last_activity_at' THEN t.last_activity_at::text
                        WHEN 'post_count' THEN LPAD(post_count::text, 10, '0')
                        WHEN 'view_count' THEN LPAD(view_count::text, 10, '0')
                        WHEN 'title' THEN title
                        ELSE last_activity_at::text
                    END
                ELSE NULL
            END DESC NULLS LAST,
            CASE :sortDirection
                WHEN 'ASC' THEN
                    CASE :sortBy
                        WHEN 'created_at' THEN t.created_at::text
                        WHEN 'last_activity_at' THEN t.last_activity_at::text
                        WHEN 'post_count' THEN LPAD(post_count::text, 10, '0')
                        WHEN 'view_count' THEN LPAD(view_count::text, 10, '0')
                        WHEN 'title' THEN title
                        ELSE last_activity_at::text
                    END
                ELSE NULL
            END ASC NULLS FIRST,
            id
        LIMIT :limit OFFSET :offset
        """)
    Flux<ThreadEntity> findAllPaginated(
            @Param("viewerId") UUID viewerId,
            @Param("categoryId") UUID categoryId,
            @Param("creatorId") UUID creatorId,
            @Param("threadType") String threadType,
            @Param("threadStatus") String threadStatus,
            @Param("isDeleted") Boolean isDeleted,
            @Param("isFeatured") Boolean isFeatured,
            @Param("hasContentWarning") Boolean hasContentWarning,
            @Param("isBookmarked") Boolean isBookmarked,
            @Param("isWatched") Boolean isWatched,
            @Param("categoryTagId") UUID categoryTagId,
            @Param("search") String search,
            @Param("sortBy") String sortBy,
            @Param("sortDirection") String sortDirection,
            @Param("limit") int limit,
            @Param("offset") int offset
    );

    @Query("""
        SELECT COUNT(*) FROM forum_threads t
        INNER JOIN forum_categories c ON t.category_id = c.id
        WHERE (:categoryId IS NULL OR category_id = :categoryId::uuid)
            AND (:creatorId IS NULL OR creator_id = :creatorId::uuid)
            AND (:threadType IS NULL OR thread_type = :threadType::thread_type_enum)
            AND (:threadStatus IS NULL OR thread_status = :threadStatus::thread_status_enum)
            AND (:isDeleted IS NULL OR is_deleted = :isDeleted)
            AND (:isFeatured IS NULL OR is_featured = :isFeatured)
            AND (:hasContentWarning IS NULL OR
                    (CASE WHEN :hasContentWarning = true
                     THEN t.content_warning_type != 'NONE'
                     ELSE t.content_warning_type = 'NONE' END))
        
            AND (:search IS NULL
                OR to_tsvector('public.english_unaccent', coalesce(t.title, ''))
                    @@ websearch_to_tsquery('public.english_unaccent', :search)
                OR public.unaccent_immutable(t.title) % public.unaccent_immutable(:search)
            )
        
            AND c.is_active = TRUE
        
            -- Bookmark filter using EXISTS
            AND (:isBookmarked IS NULL OR
                (:isBookmarked = true AND EXISTS (
                    SELECT 1 FROM thread_bookmarks b
                    WHERE b.thread_id = t.id AND b.user_id = :viewerId
                    )) OR
                (:isBookmarked = false AND NOT EXISTS (
                    SELECT 1 FROM thread_bookmarks b
                    WHERE b.thread_id = t.id AND b.user_id = :viewerId
                    ))
                )
        
            -- Watch filter using EXISTS
            AND (:isWatched IS NULL OR
                (:isWatched = true AND EXISTS (
                    SELECT 1 FROM watch_threads w
                    WHERE w.thread_id = t.id AND w.user_id = :viewerId
                    )) OR
                (:isWatched = false AND NOT EXISTS (
                    SELECT 1 FROM watch_threads w
                    WHERE w.thread_id = t.id AND w.user_id = :viewerId
                    ))
                )
        
            -- Category Tag filter
            AND (:categoryTagId IS NULL OR t.category_id IN (
                SELECT a.category_id
                FROM category_tag_assignments a
                WHERE a.tag_id = :categoryTagId
            ))
        """)
    Mono<Long> countAllPaginated(
            @Param("viewerId") UUID viewerId,
            @Param("categoryId") UUID categoryId,
            @Param("creatorId") UUID creatorId,
            @Param("threadType") String threadType,
            @Param("threadStatus") String threadStatus,
            @Param("isDeleted") Boolean isDeleted,
            @Param("isFeatured") Boolean isFeatured,
            @Param("hasContentWarning") Boolean hasContentWarning,
            @Param("isBookmarked") Boolean isBookmarked,
            @Param("isWatched") Boolean isWatched,
            @Param("categoryTagId") UUID categoryTagId,
            @Param("search") String search
    );

    // ==================== CATEGORY-SPECIFIC PAGINATED QUERIES ====================
    @Query("""
        SELECT t.* FROM forum_threads t
        INNER JOIN forum_categories c ON t.category_id = c.id
        WHERE t.category_id = :categoryId
            AND t.is_deleted = false
            AND category_is_visible(c.id, :viewerId, :isAdmin, :isModeratorOrAdmin, :isVerified)
        ORDER BY t.is_sticky DESC, t.last_activity_at DESC
        LIMIT :limit OFFSET :offset
        """)
    Flux<ThreadEntity> findActiveThreadsByCategoryPaginated(
            @Param("categoryId") UUID categoryId,
            @Param("viewerId") UUID viewerId,
            @Param("isAdmin") boolean isAdmin,
            @Param("isModeratorOrAdmin") boolean isModeratorOrAdmin,
            @Param("isVerified") boolean isVerified,
            @Param("limit") int limit,
            @Param("offset") int offset
    );

    @Query("""
        SELECT COUNT(*) FROM forum_threads t
        INNER JOIN forum_categories c ON t.category_id = c.id
        WHERE t.category_id = :categoryId
            AND t.is_deleted = false
            AND category_is_visible(c.id, :viewerId, :isAdmin, :isModeratorOrAdmin, :isVerified)
        """)
    Mono<Long> countActiveThreadsByCategory(
            @Param("categoryId") UUID categoryId,
            @Param("viewerId") UUID viewerId,
            @Param("isAdmin") boolean isAdmin,
            @Param("isModeratorOrAdmin") boolean isModeratorOrAdmin,
            @Param("isVerified") boolean isVerified
    );

    // ==================== VIEW COUNT ====================


    @Query("UPDATE forum_threads SET view_count = view_count + 1 WHERE id = :threadId")
    Mono<Void> incrementViewCount(@Param("threadId") UUID threadId);

    // ==================== SOFT DELETE ====================
    @Query("UPDATE forum_threads SET is_deleted = true, updated_at = NOW() WHERE id = :threadId")
    Mono<Void> softDeleteThread(@Param("threadId") UUID threadId);

    @Query("UPDATE forum_threads SET is_deleted = false, updated_at = NOW() WHERE id = :threadId")
    Mono<Void> restoreThread(@Param("threadId") UUID threadId);

    // ==================== BEST ANSWER ====================
    @Query("""
        UPDATE forum_threads
        SET best_answer_post_id = :postId,
            resolved_at = NOW(),
            resolved_by_user_id = :resolvedByUserId,
            thread_status = 'RESOLVED',
            updated_at = NOW()
        WHERE id = :threadId
        """)
    Mono<Void> setBestAnswer(
            @Param("postId") UUID postId,
            @Param("threadId") UUID threadId,
            @Param("resolvedByUserId") UUID resolvedByUserId
    );

    @Query("""
        UPDATE forum_threads
        SET best_answer_post_id = NULL,
            resolved_at = NULL,
            thread_status = 'OPEN',
            updated_at = NOW()
        WHERE id = :threadId
        """)
    Mono<Void> clearBestAnswer(
            @Param("threadId") UUID threadId
    );



    // ==================== EXISTENCE CHECKS ====================
    Mono<Boolean> existsByIdAndIsDeletedFalse(UUID id);

    @Query("SELECT EXISTS(SELECT 1 FROM forum_threads WHERE category_id = :categoryId)")
    Mono<Boolean> existsByCategoryId(@Param("categoryId") UUID categoryId);

    // ==================== THREAD ACTIONS ====================

    @Query("UPDATE forum_threads SET thread_status = :status::thread_status_enum, updated_at = NOW() WHERE id = :threadId")
    Mono<Void> updateThreadStatus(@Param("threadId") UUID threadId,@Param("status") String status);

    @Query("UPDATE forum_threads SET lock_reason = NULL, locked_by = NULL, locked_at = NULL, lock_expires_at = NULL WHERE id = :threadId")
    Mono<Void> clearLockMetadata(@Param("threadId") UUID threadId);

    @Query("UPDATE forum_threads SET lock_reason = :lockReason, locked_by = :moderatorId, locked_at = NOW() WHERE id = :threadId")
    Mono<Void> updateLockReason(@Param("threadId") UUID threadId,@Param("lockReason") String lockReason, @Param("moderatorId") UUID moderatorId);

    @Query("UPDATE forum_threads SET lock_expires_at = :lockExpiry WHERE id = :threadId")
    Mono<Void> updateLockExpiry(@Param("threadId")UUID threadId, @Param("lockExpiry") Instant lockExpiry);

    @Query("""
            UPDATE forum_threads
            SET thread_status = 'OPEN', lock_reason = NULL, locked_by = NULL, locked_at = NULL, lock_expires_at = NULL
            WHERE thread_STATUS = 'CLOSED'
            AND lock_expires_at IS NOT NULL
            AND lock_expires_at < NOW()
            """)
    Mono<Integer> unlockExpiredThreads();

    @Query("UPDATE forum_threads SET is_sticky = :sticky, updated_at = NOW() WHERE id = :threadId")
    Mono<Void> updateStickyStatus(@Param("threadId") UUID threadId,@Param("sticky") boolean sticky);

    @Query("UPDATE forum_threads SET is_featured = :featured, updated_at = NOW() WHERE id = :threadId")
    Mono<Void> updateFeaturedStatus(@Param("threadId") UUID threadId, @Param("featured") boolean featured);

    @Query("UPDATE forum_threads SET category_id = :categoryId, updated_at = NOW() WHERE id = :threadId")
    Mono<Void> moveThread(@Param("threadId") UUID threadId,@Param("categoryId") UUID categoryId);

    // ==================== POST COUNT OPERATIONS ====================

    // For batch operations (merge, split)
    @Query("UPDATE forum_threads SET post_count = post_count + :increment WHERE id = :threadId")
    Mono<Void> incrementPostCount(@Param("threadId") UUID threadId, @Param("increment") int increment);


    @Query("UPDATE forum_threads SET post_count = post_count - :decrement WHERE id = :threadId")
    Mono<Void> decrementPostCount(@Param("threadId") UUID threadId, @Param("decrement") int decrement);

    // Recalculate from scratch (when counts get out of sync)
    @Query("UPDATE forum_threads SET post_count = (SELECT COUNT(*) FROM forum_posts WHERE thread_id = :threadId AND is_deleted = false) WHERE id = :threadId")
    Mono<Void> recalculatePostCount(@Param("threadId") UUID id);

    @Query("UPDATE forum_threads SET last_activity_at = NOW() WHERE id = :threadId")
    Mono<Void> updateLastActivity(@Param("threadId") UUID threadId);


    /**
     * Batch fetch thread counts for categories
     */
    @Query("""
        SELECT category_id, COUNT(*) as count
        FROM forum_threads
        WHERE category_id IN (:categoryIds)
        AND is_deleted = false
        AND category_is_visible(category_id, :viewerId, :isAdmin, :isModeratorOrAdmin, :isVerified)
        GROUP BY category_id
    """)
    Flux<ThreadCountRecord> findVisibleThreadCountsByCategoryIds(
            @Param("categoryIds") List<UUID> categoryIds,
            @Param("viewerId") UUID viewerId,
            @Param("isAdmin") boolean isAdmin,
            @Param("isModeratorOrAdmin") boolean isModeratorOrAdmin,
            @Param("isVerified") boolean isVerified
    );

    /**
     * Methods for enriching responses
     */

    @Query("""
        SELECT t.id as thread_id,
               t.title,
               t.thread_type,
               t.thread_status,
               t.post_count,
               t.view_count,
               t.last_activity_at,
               t.content_warning_type,
               t.is_sticky,
               t.is_featured,
               t.is_deleted,
               t.category_id,
               t.creator_id,
               category_is_visible(c.id, :viewerId, :isAdmin, :isModeratorOrAdmin, :isVerified) AS is_category_visible,

                 -- Creator (for the thread)
               u.id AS creator_id,
               u.first_name AS creator_first_name,
               u.last_name AS creator_last_name,
               u.username AS creator_username,
               u.display_name AS creator_display_name,
               u.avatar_url AS creator_avatar_url,
               u.last_active_at AS creator_last_active_at,
               profile_is_visible(u.keycloak_id, :viewerId, :isAdmin, :isModeratorOrAdmin) AS creator_is_visible
 
        FROM forum_threads t
        INNER JOIN forum_categories c ON t.category_id = c.id
        LEFT JOIN app_users u ON t.creator_id = u.keycloak_id
        WHERE t.id = :threadId
    """)
    Mono<ThreadProjection> findThreadProjectionById(
            @Param("threadId") UUID threadId,
            @Param("viewerId") UUID viewerId,
            @Param("isAdmin") boolean isAdmin,
            @Param("isModeratorOrAdmin") boolean isModeratorOrAdmin,
            @Param("isVerified") boolean isVerified
    );

    @Query("""
        SELECT t.id as thread_id,
               t.title,
               t.thread_type,
               t.thread_status,
               t.post_count,
               t.view_count,
               t.last_activity_at,
               t.content_warning_type,
               t.is_sticky,
               t.is_featured,
               t.is_deleted,
               t.category_id,
               t.creator_id,
               category_is_visible(c.id, :viewerId, :isAdmin, :isModeratorOrAdmin, :isVerified) AS is_category_visible,
    
                   -- Creator (for the thread)
               u.id AS creator_id,
               u.first_name AS creator_first_name,
               u.last_name AS creator_last_name,
               u.username AS creator_username,
               u.display_name AS creator_display_name,
               u.avatar_url AS creator_avatar_url,
               u.last_active_at AS creator_last_active_at,
               profile_is_visible(u.keycloak_id, :viewerId, :isAdmin, :isModeratorOrAdmin) AS creator_is_visible
    
        FROM forum_threads t
        INNER JOIN forum_categories c ON t.category_id = c.id
        LEFT JOIN app_users u ON t.creator_id = u.keycloak_id
        WHERE t.id IN (:threadIds)
    """)
    Flux<ThreadProjection> findThreadProjectionsByIds(
            @Param("threadIds") List<UUID> threadIds,
            @Param("viewerId") UUID viewerId,
            @Param("isAdmin") boolean isAdmin,
            @Param("isModeratorOrAdmin") boolean isModeratorOrAdmin,
            @Param("isVerified") boolean isVerified
    );


}
