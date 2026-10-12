package com.mentalhealthforum.mentalhealthforum_backend.repository;

import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.ProfileVisibilityRecord;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.UserProjection;
import com.mentalhealthforum.mentalhealthforum_backend.model.AppUserEntity;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Reactive Repository for the application's internal AppUserEntity profiles (R2DBC).
 */
@Repository
public interface AppUserRepository extends R2dbcRepository<AppUserEntity, UUID> {

    Mono<AppUserEntity> findAppUserByKeycloakId(String keycloakId);

    Mono<AppUserEntity> findAppUserByEmail(String email);

    Mono<Boolean> existsByKeycloakId(UUID keycloakId);


    @Query("""
        SELECT u.keycloak_id,
               u.first_name,
               u.last_name,
               u.username,
               u.display_name,
               u.avatar_url,
               u.last_active_at
            profile_is_visible(u.keycloak_id, :viewerId, :isAdmin, :isModeratorOrAdmin) AS is_visible
        FROM app_users u
        WHERE u.keycloak_id = :userId
    """)
    Mono<UserProjection> findUserProjectionByKeycloakId(
            @Param("userIds") UUID userId,
            @Param("viewerId") UUID viewerId,
            @Param("isAdmin") boolean isAdmin,
            @Param("isModeratorOrAdmin") boolean isModeratorOrAdmin
    );

    @Query("""
        SELECT u.keycloak_id,
               u.first_name,
               u.last_name,
               u.username,
               u.display_name,
               u.avatar_url,
               u.last_active_at
            profile_is_visible(u.keycloak_id, :viewerId, :isAdmin, :isModeratorOrAdmin) AS is_visible
        FROM app_users u
        WHERE u.keycloak_id IN (:userIds)
    """)
    Flux<UserProjection> findUserProjectionsByKeycloakIds(
            @Param("userIds") List<UUID> userIds,
            @Param("viewerId") UUID viewerId,
            @Param("isAdmin") boolean isAdmin,
            @Param("isModeratorOrAdmin") boolean isModeratorOrAdmin
    );


    /**
     * Batch fetch users by Keycloak IDs
     */
    @Query("SELECT * FROM app_users WHERE keycloak_id IN (:ids)")
    Flux<AppUserEntity> findAppUsersByKeycloakIds(@Param("ids") List<UUID> ids);

    @Query("""
        SELECT u.keycloak_id AS userId,
            profile_is_visible(u.keycloak_id, :viewerId, :isAdmin, :isModeratorOrAdmin) AS visible
        FROM app_users u
        WHERE u.keycloak_id IN (:userIds)
    """)
    Flux<ProfileVisibilityRecord> checkProfileVisibilityBatch(
            @Param("userIds") List<UUID> userIds,
            @Param("viewerId") UUID viewerId,
            @Param("isAdmin") boolean isAdmin,
            @Param("isModeratorOrAdmin") boolean isModeratorOrAdmin
    );

    @Modifying
    @Query("""
        UPDATE app_users
        SET email = :email
        WHERE keycloak_id = :keycloakId
    """)
   Mono<Void> updateLocalEmail(UUID keycloakId, String email);

    // ==================== PAGINATED QUERIES ====================

    @Query("""
            SELECT u.*
            FROM app_users u
            WHERE (:isActive IS NULL OR
                (:isActive = true AND u.account_status = 'ACTIVE') OR
                (:isActive = false AND u.account_status != 'ACTIVE')
                )
           
              AND (:roles IS NULL OR u.roles && :roles)
              AND (:groups IS NULL OR u.groups && :groups)
           
              -- Search: GIN index, accent-insensitive, exact word matching  + Trigram (typo/partial) fallback
              AND (:search IS NULL
          
                  OR to_tsvector('public.simple_unaccent', coalesce(u.display_name, ''))
                        @@ websearch_to_tsquery('public.simple_unaccent', :search)
           
                  OR public.unaccent_immutable(u.display_name) % public.unaccent_immutable(:search)
              )
           
              -- Connection filter
              AND (:isConnected IS NULL OR
                    (:isConnected = true AND EXISTS(
                        SELECT 1 FROM user_connections c
                        WHERE (c.user_1 = :currentUserId OR c.user_2 = :currentUserId)
                            AND (c.user_1 = keycloak_id OR c.user_2 = keycloak_id)
                            AND c.status = 'ACCEPTED'
                    )) OR
                    (:isConnected = false AND NOT EXISTS(
                         SELECT 1 FROM user_connections c
                            WHERE (c.user_1 = :currentUserId OR c.user_2 = :currentUserId)
                                AND (c.user_1 = keycloak_id OR c.user_2 = keycloak_id)
                                AND c.status = 'ACCEPTED'
                    ))
                  )
           
              -- Profile Visibility Filter (centralised)
              AND profile_is_visible(u.keycloak_id, :currentUserId, :isAdmin, :isModeratorOrAdmin)
     
            ORDER BY
                -- 1. Current user first
                CASE WHEN :currentUserId IS NOT NULL AND :currentUserFirst = true
                    AND u.keycloak_id = :currentUserId::uuid
                         THEN 0 ELSE 1 END,
           
                -- 2. Sort by selected field and direction: DESC (ALL CAST TO TEXT to fix type mismatch)
                CASE :sortDirection
                    WHEN 'DESC' THEN
                        CASE :sortBy
                            WHEN 'date_joined' THEN u.date_joined::text
                            WHEN 'posts_count' THEN LPAD(u.posts_count::text, 10, '0')
                            WHEN 'reputation_score' THEN LPAD(TO_CHAR(u.reputation_score, 'FM999999.99'), 15, '0')
                            WHEN 'last_posted_at' THEN u.last_posted_at::text
                            WHEN 'last_active_at' THEN u.last_active_at::text
                            WHEN 'display_name' THEN COALESCE(NULLIF(u.display_name, ''), 'zzzzzzzz')
                            ELSE NULL
                        END
                    ELSE NULL
                END DESC NULLS LAST,
           
                -- 3. Sort by selected field and direction: ASC (ALL CAST TO TEXT to fix type mismatch)
                CASE :sortDirection
                    WHEN 'ASC' THEN
                        CASE :sortBy
                            WHEN 'date_joined' THEN u.date_joined::text
                            WHEN 'posts_count' THEN LPAD(u.posts_count::text, 10, '0')
                            WHEN 'reputation_score' THEN LPAD(TO_CHAR(u.reputation_score, 'FM999999.99'), 15, '0')
                            WHEN 'last_posted_at' THEN u.last_posted_at::text
                            WHEN 'last_active_at' THEN u.last_active_at::text
                            WHEN 'display_name' THEN COALESCE(NULLIF(u.display_name, ''), 'zzzzzzzz')
                            ELSE NULL
                        END
                    ELSE NULL
                END ASC NULLS FIRST,
           
                -- 4. Tie breaker for deterministic ordering
                u.keycloak_id
            LIMIT :limit OFFSET :offset;
           """)
    Flux<AppUserEntity> findAppUsersPaginated(
            @Param("isActive") Boolean isActive,
            @Param("roles") String[] roles,
            @Param("groups") String[] groups,
            @Param("currentUserId") UUID currentUserId,
            @Param("currentUserFirst") boolean currentUserFirst,
            @Param("isAdmin") boolean isAdmin,
            @Param("isModeratorOrAdmin") boolean isModeratorOrAdmin,
            @Param("isConnected") Boolean isConnected,
            @Param("search") String search,
            @Param("sortBy") String sortBy,
            @Param("sortDirection") String sortDirection,
            @Param("limit") int limit,
            @Param("offset") int offset
    );

    @Query("""
            SELECT COUNT(*) FROM app_users u
            WHERE (:isActive IS NULL OR
                (:isActive = true AND u.account_status = 'ACTIVE') OR
                (:isActive = false AND u.account_status != 'ACTIVE')
                )
            
              AND (:roles IS NULL OR u.roles && :roles)
              AND (:groups IS NULL OR u.groups && :groups)

              AND (:search IS NULL
            
                  OR to_tsvector('public.simple_unaccent', coalesce(u.display_name, ''))
                        @@ websearch_to_tsquery('public.simple_unaccent', :search)
           
                  OR public.unaccent_immutable(u.display_name) % public.unaccent_immutable(:search)
              )
            
              AND (:isConnected IS NULL OR
                    (:isConnected = true AND EXISTS(
                        SELECT 1 FROM user_connections c
                        WHERE (c.user_1 = :currentUserId OR c.user_2 = :currentUserId)
                            AND (c.user_1 = keycloak_id OR c.user_2 = keycloak_id)
                            AND c.status = 'ACCEPTED'
                    )) OR
                    (:isConnected = false AND NOT EXISTS(
                         SELECT 1 FROM user_connections c
                            WHERE (c.user_1 = :currentUserId OR c.user_2 = :currentUserId)
                                AND (c.user_1 = keycloak_id OR c.user_2 = keycloak_id)
                                AND c.status = 'ACCEPTED'
                    ))
              )
            
              -- Profile Visibility Filter (centralised)
              AND profile_is_visible(u.keycloak_id, :currentUserId, :isAdmin, :isModeratorOrAdmin)
           
            """)
    Mono<Long> countAppUsersWithFilters(
            @Param("isActive") Boolean isActive,
            @Param("roles") String[] roles,
            @Param("groups") String[] groups,
            @Param("currentUserId") UUID currentUserId,
            @Param("isAdmin") boolean isAdmin,
            @Param("isModeratorOrAdmin") boolean isModeratorOrAdmin,
            @Param("isConnected") Boolean isConnected,
            @Param("search") String search
    );

    /**
     * Updates the last login timestamp for a user.
     * Called on successful authentication.
     */
    @Query("""
        UPDATE app_users
        SET
            last_login_at = :timestamp,
            last_active_at = :timestamp,
            last_active_updated_at = :timestamp
        WHERE keycloak_id = :keycloakId
        AND account_status IN ('ACTIVE')
    """)
    Mono<Integer> recordLoginActivity(
            @Param("keycloakId") UUID keycloakId,
            @Param("timestamp") Instant timestamp
    );

    /**
     * Updates the last active_at timestamp for a user
     * Used during login, token refresh, and API activity
     */
    @Query("""
        UPDATE app_users
        SET last_active_at = :timestamp, last_active_updated_at = :timestamp
        WHERE keycloak_id = :keycloakId
        AND account_status = 'ACTIVE'
    """)
    Mono<Integer> updateLastActive(
            @Param("keycloakId") UUID keycloakId,
            @Param("timestamp") Instant timestamp
    );

    /**
     * Reactivates a user account.
     * Called when a user cancels their pending deletion.
     * */
    @Query("""
        UPDATE app_users
        SET
            account_status = 'ACTIVE',
            deletion_requested_at = null,
            deletion_scheduled_at = null
        WHERE keycloak_id = :keycloakId
    """)
    Mono<Integer> reactivateUser(@Param("keycloakId") UUID keycloakId);

    /**
     * Deactivates a user account.
     * Called when a user deletes their account or admin disables them.
     * */
    @Query("""
        UPDATE app_users
        SET
            account_status = 'PENDING_DELETION',
            deletion_requested_at = :requestedAt,
            deletion_scheduled_at = :scheduledAt
        WHERE keycloak_id = :keycloakId
    """)
    Mono<Integer> deactivateUser(
            @Param("keycloakId") UUID keycloakId,
            @Param("requestedAt") Instant requestedAt,
            @Param("scheduledAt") Instant scheduledAt
    );

    @Query("""
        SELECT * FROM app_users
        WHERE account_status = 'PENDING_DELETION'
            AND deletion_scheduled_at < :now
    """)
    Flux<AppUserEntity> findPendingDeletionAccounts(@Param("now") Instant now);
}
