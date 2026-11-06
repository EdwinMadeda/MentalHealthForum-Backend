package com.mentalhealthforum.mentalhealthforum_backend.service.impl;

import com.mentalhealthforum.mentalhealthforum_backend.dto.PaginatedResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.ViewerContext;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.FilterMetadata;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.FilterOption;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.SortOption;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.UserHistoryFilterDto;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.UserProjection;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser.*;

import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserDetails;
import com.mentalhealthforum.mentalhealthforum_backend.enums.GroupPath;
import com.mentalhealthforum.mentalhealthforum_backend.enums.UserAuditAction;
import com.mentalhealthforum.mentalhealthforum_backend.enums.UserAuditReasonKey;

import com.mentalhealthforum.mentalhealthforum_backend.enums.listings.UserHistorySortField;
import com.mentalhealthforum.mentalhealthforum_backend.exception.error.InvalidPaginationException;
import com.mentalhealthforum.mentalhealthforum_backend.model.UserAuditLogEntity;
import com.mentalhealthforum.mentalhealthforum_backend.repository.AppUserRepository;
import com.mentalhealthforum.mentalhealthforum_backend.repository.UserAuditLogRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Service for logging admin-initiated user changes to the audit log.
 *
 * <p>This service is responsible for:
 * <ul>
 *   <li>Creating audit log entries for admin actions</li>
 *   <li>Retrieving audit history for a user</li>
 *   <li>Resolving reason definitions and display names</li>
 * </ul>
 *
 * <p><b>Note:</b> This service is only for admin-initiated changes.
 * User-initiated changes (login, password change, profile update)
 * are not logged here.
 */
@Service
public class UserAuditServiceImpl implements UserAuditService {

    private static final Logger log = LoggerFactory.getLogger(UserAuditServiceImpl.class);

    private static final int RECENT_HISTORY_LIMIT = 5;

    private final UserAuditLogRepository auditLogRepository;
    private final AppUserRepository appUserRepository;


    public UserAuditServiceImpl(
            UserAuditLogRepository auditLogRepository,
            AppUserRepository appUserRepository) {
        this.auditLogRepository = auditLogRepository;
        this.appUserRepository = appUserRepository;

    }

    // ============================================================
    // AUDIT LOGGING
    // ============================================================

    // Logs an admin-initiated action for a user.
    @Override
    public Mono<UserAuditLogEntity> logAction(
            UUID userId,
            UserAuditAction action,
            UserAuditSnapshot oldValue,
            UserAuditSnapshot newValue,
            UUID performedBy,
            UserAuditReasonKey reasonKey,
            String customReason
    ){
        UserAuditLogEntity auditLog = new UserAuditLogEntity(
                userId,
                action,
                oldValue,
                newValue,
                performedBy,
                reasonKey,
                customReason
        );

        return auditLogRepository.save(auditLog);
    }

    @Override
    public Mono<UserAuditLogEntity> logAdministrativeCorrection(
            UUID userId,
            GroupPath oldGroup,
            GroupPath newGroup,
            UUID performedBy,
            UserAuditReasonKey reasonKey,
            String customReason
    ){
        // Administrative corrections always log GROUP_CHANGED, regardless of
        // hierarchy. The selected reason determines the "why," not the action type.
        return logAction(
                userId,
                UserAuditAction.GROUP_CHANGED,
                UserAuditSnapshot.forGroup(oldGroup),
                UserAuditSnapshot.forGroup(newGroup),
                performedBy,
                reasonKey,
                customReason
        );
    }

    // Convenience method for logging group change
    @Override
    public Mono<UserAuditLogEntity> logGroupChange(
            UUID userId,
            GroupContext context,
            GroupPath oldGroup,
            GroupPath newGroup,
            UUID performedBy,
            UserAuditReasonKey reasonKey,
            String customReason
    ){
        // Derive action type:
        //  - If a reason is provided, its action type wins (enables corrections:
        //    a valid single-step transition logged as GROUP_CHANGED when the admin
        //    selected a GROUP_CHANGED-typed reason).
        //  - If no reason (custom-only), fall back to the hierarchy action
        //    (first element of the LinkedHashSet returned by forGroupChange).
        UserAuditAction actionType = (reasonKey != null)
            ? reasonKey.getActionType()
            : UserAuditAction.forGroupChange(context, oldGroup, newGroup)
              .stream()
              .findFirst()
              .orElseThrow(() -> new IllegalStateException(
                    "No action type for context " + context +
                    " and transition " + oldGroup + " → " + newGroup));

        return logAction(
                userId,
                actionType,
                UserAuditSnapshot.forGroup(oldGroup),
                UserAuditSnapshot.forGroup(newGroup),
                performedBy,
                reasonKey,
                customReason
        );

    }

    // Convenience method for logging an enabled status change
    @Override
    public Mono<UserAuditLogEntity> logEnabledChange(
            UUID userId,
            Boolean oldEnabled,
            Boolean newEnabled,
            UUID performedBy,
            UserAuditReasonKey reasonKey,
            String customReason
    ){
        UserAuditAction action = UserAuditAction.forEnabledChange(newEnabled);

        return logAction(
                userId,
                action,
                UserAuditSnapshot.forEnabled(oldEnabled),
                UserAuditSnapshot.forEnabled(newEnabled),
                performedBy,
                reasonKey,
                customReason
        );

    }

    // Convenience method for logging a user created
    @Override
    public Mono<UserAuditLogEntity> logUserCreated(
            UUID userId,
            GroupPath group,
            UUID performedBy
    ){
        return logAction(
                userId,
                UserAuditAction.CREATED,
                null,
                UserAuditSnapshot.forGroup(group),
                performedBy,
                null,
                null
        );

    }

    // Convenience method for logging a user created
    @Override
    public Mono<UserAuditLogEntity> logInviteReissued(
            UUID userId,
            GroupPath oldGroup,
            GroupPath newGroup,
            UUID performedBy,
            UserAuditReasonKey reasonKey,
            String customReason
    ){
        return logAction(
                userId,
                UserAuditAction.INVITE_REISSUED,
                UserAuditSnapshot.forGroup(oldGroup),
                UserAuditSnapshot.forGroup(newGroup),
                performedBy,
                reasonKey,
                customReason
        );

    }

    // Convenience method for logging a user created
    @Override
    public Mono<UserAuditLogEntity> logInviteRevoked(
            UUID userId,
            UUID performedBy,
            UserAuditReasonKey reasonKey,
            String customReason
    ){
        return logAction(
                userId,
                UserAuditAction.INVITE_REVOKED,
                null,
                null,
                performedBy,
                reasonKey,
                customReason
        );

    }

    // Convenience method for logging a user created
    @Override
    public Mono<UserAuditLogEntity> logSynced(
            UUID userId,
            GroupPath group,
            UUID performedBy
    ){
        return logAction(
                userId,
                UserAuditAction.SYNCED,
                null,
                UserAuditSnapshot.forGroup(group),
                performedBy,
                null,
                null
        );

    }

    // ============================================================
    // HISTORY RETRIEVAL
    // ============================================================

    // Retrieves the most recent N audit history entries for a user.
    @Override
    public Flux<UserHistoryEntry> getRecentUserHistory(UUID userId, ViewerContext viewerContext){
        return auditLogRepository.findRecentByUserId(userId, RECENT_HISTORY_LIMIT)
                .collectList()
                .flatMapMany(auditLogs -> enrichedHistoryWithBatchData(auditLogs, viewerContext)
                        .flatMapMany(enriched -> Flux.fromIterable(enriched.entries))
                );
    }

    // Retrieves the full audit history for a user, ordered newest first.
    @Override
    public Flux<UserHistoryEntry> getUserHistoryList(UUID userId, ViewerContext viewerContext){
        return auditLogRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .collectList()
                .flatMapMany(auditLogs -> enrichedHistoryWithBatchData(auditLogs, viewerContext)
                        .flatMapMany(enriched -> Flux.fromIterable(enriched.entries)));
    }

    @Override
    public Mono<PaginatedResponse<UserHistoryEntry>> getUserHistoryPaginated(
            int page,
            int size,
            UUID userId,
            UUID performedBy,
            UserAuditAction[] actionTypes,
            String search,
            UserHistorySortField sortBy,
            String sortDirection,
            ViewerContext viewerContext){

        if (page < 0 || size <= 0) {
            log.error("Invalid pagination parameters (getUserHistoryPaginated) : page={}, size={}", page, size);
            throw new InvalidPaginationException();
        }

        int offset = page * size;

        String [] effectiveActionTypes = (actionTypes == null || actionTypes.length == 0)
                ? null
                : Arrays.stream(actionTypes).map(Enum::name).toArray(String[]::new);

        String effectiveSearch = (search == null || search.trim().isEmpty()) ? null : search.trim();

        UserHistorySortField sortByField = sortBy != null ? sortBy : UserHistorySortField.DEFAULT;
        String effectiveSortDirection = sortByField.determineSortDirection(sortDirection);

        return auditLogRepository.findByUserIdPaginated(
                        userId, performedBy,
                        effectiveActionTypes,
                        effectiveSearch,
                        effectiveSortDirection, size, offset
                )
                .collectList()
                .zipWith(auditLogRepository.countUserHistoryWithFilters(
                        userId, performedBy,
                        effectiveActionTypes,
                        effectiveSearch
                ))
                .flatMap(tuple -> {
                    List<UserAuditLogEntity> auditLogs = tuple.getT1();
                    long totalCount = tuple.getT2();

                    if(auditLogs.isEmpty()){
                        FilterMetadata<Object> filters = FilterMetadata.builder()
                                .sortOptions(getUserHistorySortOptions())
                                .build();
                        return Mono.just(new PaginatedResponse<>(List.of(), page, size, totalCount, filters));
                    }

                    return enrichedHistoryWithBatchData(auditLogs, viewerContext)
                            .map(enriched -> {

                                FilterMetadata<UserHistoryFilterDto> filters = buildUserHistoryFilters(enriched);
                                return new PaginatedResponse<>(enriched.entries, page, size, totalCount, filters
                                );
                            });

                });

    }

    @Override
    public Mono<PaginatedResponse<UserHistoryEntry>> getMyHistoryPaginated(
            int page,
            int size,
            UserHistorySortField sortBy,
            String sortDirection,
            ViewerContext viewerContext){

        if (page < 0 || size <= 0) {
            log.error("Invalid pagination parameters (getMyHistoryPaginated) : page={}, size={}", page, size);
            throw new InvalidPaginationException();
        }

        int offset = page * size;

        UUID userId = UUID.fromString(viewerContext.getUserId());

        UserHistorySortField sortByField = sortBy != null ? sortBy : UserHistorySortField.DEFAULT;
        String effectiveSortDirection = sortByField.determineSortDirection(sortDirection);

        return auditLogRepository.findByUserIdPaginated(
                         userId, null,
                        null, null,
                        effectiveSortDirection, size, offset
                )
                .collectList()
                .zipWith(auditLogRepository.countUserHistoryWithFilters(userId, null, null, null))
                .flatMap(tuple -> {
                    List<UserAuditLogEntity> auditLogs = tuple.getT1();
                    long totalCount = tuple.getT2();

                    FilterMetadata<Object> filters = FilterMetadata.builder()
                            .sortOptions(getUserHistorySortOptions())
                            .build();

                    if(auditLogs.isEmpty()){
                        return Mono.just(new PaginatedResponse<>(List.of(), page, size, totalCount, filters));
                    }

                    return enrichedHistoryWithBatchData(auditLogs, viewerContext)
                            .map(enriched -> {

                                // Anonymize for user view
                                List<UserHistoryEntry> anonymizedEntries = enriched.entries.stream()
                                            .map(this::anonymizeForUser)
                                            .toList();

                                return new PaginatedResponse<>(anonymizedEntries, page, size, totalCount, filters);

                            });

                });


    }

    // ============================================================
    // REASON DEFINITION RETRIEVAL
    // ============================================================

    // Retrieves all active reason definitions.
    @Override
    public Mono<List<UserAuditReasonDefinitionGroupedDto>> getAllReasonDefinitions(){
        List<UserAuditReasonDefinitionGroupedDto> groupedDefinitions = Arrays.stream(UserAuditReasonKey.values())
                .collect(Collectors.groupingBy(
                        UserAuditReasonKey::getActionType,
                        Collectors.mapping(UserAuditReasonKey::toDto, Collectors.toList())
                ))
                .entrySet().stream()
                .map(entry -> {
                    UserAuditAction actionType = entry.getKey();
                    List<UserAuditReasonDefinitionDto> sortedReasons = entry.getValue().stream()
                            .sorted(Comparator.comparingInt(UserAuditReasonDefinitionDto::sortOrder))
                            .toList();

                    return new UserAuditReasonDefinitionGroupedDto(
                            actionType,
                            actionType.getDisplayName(),
                            sortedReasons
                    );
                })
                .sorted(Comparator.comparing(group -> group.actionType().ordinal()))
                .toList();

        return Mono.just(groupedDefinitions);
    }

    /**
     * Enriches a list of audit log records with performer and reason details using batch fetching.
     * Uses batch fetching to avoid N+1 queries.
     */
    private Mono<EnrichedHistoryData> enrichedHistoryWithBatchData(
            List<UserAuditLogEntity> auditLogs,
            ViewerContext viewerContext
    ){

        if(auditLogs.isEmpty()){
            return Mono.just(new EnrichedHistoryData(
                    List.of(),
                    List.of(),
                    Map.of()
            ));
        }

        UUID viewerId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();

        List<UUID> allUserIds = auditLogs.stream()
                .flatMap(auditLog -> Stream.of(auditLog.getPerformedBy(), auditLog.getUserId()))
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        // Batch fetch all users
        Mono<Map<UUID, UserProjection>> usersMap = allUserIds.isEmpty()
                ? Mono.just(Map.of())
                : appUserRepository
                    .findUserProjectionsByKeycloakIds(allUserIds, viewerId, isAdmin, isModeratorOrAdmin)
                    .collectMap(UserProjection::keycloak_id);

        return usersMap
                .map(users -> {

                    List<UserHistoryEntry> entries = auditLogs.stream()
                            .map(auditLog -> {


                                UserProjection performedBy = users.getOrDefault(auditLog.getPerformedBy(), null);

                                UserProjection targetUser = users.getOrDefault(auditLog.getUserId(), null);



                                UserDetails performedByDetails = performedBy != null ? performedBy.toMinimalUserDetails(viewerContext) : UserDetails.defaultUser();

                                UserDetails targetUserDetails = targetUser != null ? targetUser.toMinimalUserDetails(viewerContext) : UserDetails.defaultUser();

                                UserAuditReasonDefinitionDto suggestedReason = auditLog.getReasonKey() != null
                                        ? auditLog.getReasonKey().toDto()
                                        : null;

                                return mapToHistoryEntryWithData(auditLog, performedByDetails, targetUserDetails, suggestedReason);
                            })
                            .toList();

                    return new EnrichedHistoryData(entries, auditLogs, users);
                });

    }

    /**
     * Internal carrier for batch-enriched history data.
     * Holds both the enriched responses and the raw data needed for future filters.
     */
    private record EnrichedHistoryData(
       List<UserHistoryEntry> entries,
       List<UserAuditLogEntity> records,
       Map<UUID, UserProjection> users
    ){}


    /**
     * Maps an audit log entity to a UserHistoryEntry using pre-fetched data.
     * This is synchronous - no async calls needed.
     */
    private UserHistoryEntry mapToHistoryEntryWithData(
            UserAuditLogEntity record,
            UserDetails performedByDetails,
            UserDetails targetUserDetails,
            UserAuditReasonDefinitionDto suggestedReason
    ) {

        return new UserHistoryEntry(
                record.getActionType().toDetail(),
                record.getOldValue(),
                record.getNewValue(),
                performedByDetails,
                targetUserDetails,
                suggestedReason,
                record.getCustomReason(),
                record.getCreatedAt()
        );

    }

    private FilterMetadata<UserHistoryFilterDto> buildUserHistoryFilters(EnrichedHistoryData data){
        // Build action type options
        Map<UserAuditAction, Long> actionCounts = data.records().stream()
                .collect(Collectors.groupingBy(
                        UserAuditLogEntity::getActionType,
                        Collectors.counting()
                ));

        List<FilterOption> actionOptions = Arrays.stream(UserAuditAction.values())
                .map(action -> FilterOption.ofEnum(
                        action.getDisplayName(),
                        action.name(),
                        action.getDescription(),
                        actionCounts.getOrDefault(action, 0L)))
                .filter(option -> option.getCount() > 0)
                .toList();

        // Build target user options (filter nulls)
        Map<UUID, Long> targetUserCounts = data.records().stream()
                .filter(record -> record.getUserId() != null)
                .collect(Collectors.groupingBy(
                        UserAuditLogEntity::getUserId,
                        Collectors.counting()
                ));

        Map<UUID, UserProjection> uniqueTargetUsers = data.users().entrySet().stream()
                .filter(entry -> targetUserCounts.containsKey(entry.getKey()))
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        Map.Entry::getValue,
                        (existing, replacement) -> existing
                ));

        List<FilterOption> targetUserOptions = uniqueTargetUsers.entrySet().stream()
                .map(entry -> {
                    UUID targetUserId = entry.getKey();
                    UserDetails targetUserDetails = entry.getValue().toUserDetails(null);
                    long count = targetUserCounts.getOrDefault(targetUserId, 0L);

                    return  FilterOption.ofUser(
                            targetUserId,
                            targetUserDetails.getDisplayName(),
                            targetUserDetails.getAvatarUrl(),
                            targetUserDetails.getInitials(),
                            count
                    );
                })
                .sorted(Comparator.comparing(FilterOption::getLabel))
                .toList();

        // Build performedBy options (filter nulls)
        Map<UUID, Long> performerCounts = data.records().stream()
                .filter(record -> record.getPerformedBy() != null)
                .collect(Collectors.groupingBy(
                        UserAuditLogEntity::getPerformedBy,
                        Collectors.counting()
                ));

        Map<UUID, UserProjection> uniquePerformers = data.users().entrySet().stream()
                .filter(entry -> performerCounts.containsKey(entry.getKey()))
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        Map.Entry::getValue,
                        (existing, replacement) -> existing
                ));

        List<FilterOption> performedByOptions = uniquePerformers.entrySet().stream()
                .map(entry -> {
                    UUID performedById = entry.getKey();
                    UserDetails performedByDetails = entry.getValue().toUserDetails(null);
                    long count = performerCounts.getOrDefault(performedById, 0L);

                    return FilterOption.ofUser(
                            performedById,
                            performedByDetails.getDisplayName(),
                            performedByDetails.getAvatarUrl(),
                            performedByDetails.getInitials(),
                            count
                    );
                })
                .sorted(Comparator.comparing(FilterOption::getLabel))
                .toList();

        UserHistoryFilterDto userHistoryFilters = UserHistoryFilterDto.builder()
                .auditActions(actionOptions)
                .performedBys(performedByOptions)
                .targetUsers(targetUserOptions)
                .build();

        return FilterMetadata.<UserHistoryFilterDto>builder()
                .filters(userHistoryFilters)
                .sortOptions(getUserHistorySortOptions())
                .build();

    }

    /**
     * Anonymizes a history entry for user self-view.
     * <p>Hides:
     * <ul>
     *   <li>Performer identity (ID, name, avatar)</li>
     *   <li>Custom reason (could contain internal notes)</li>
     * </ul>
     */
    private UserHistoryEntry anonymizeForUser(UserHistoryEntry entry){

        UserDetails anonymizedPerformedBy = UserDetails.builder()
                .userId(null)
                .displayName("Admin")
                .avatarUrl(null)
                .initials(null)
                .lastActiveAt(null)
                .build();

        return new UserHistoryEntry(
                entry.action(),
                entry.oldValue(),
                entry.newValue(),
                anonymizedPerformedBy,               //  Hide performedBy
                entry.targetUser(),
                entry.suggestedReason(),
                null,              // Hide customReason
                entry.timeStamp()
        );
    }


    private List<SortOption> getUserHistorySortOptions(){
        return Arrays.stream(
                UserHistorySortField.values())
                .map(UserHistorySortField::toSortOption)
                .toList();
    }

}
