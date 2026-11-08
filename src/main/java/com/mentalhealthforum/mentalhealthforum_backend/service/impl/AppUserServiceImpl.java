package com.mentalhealthforum.mentalhealthforum_backend.service.impl;

import com.mentalhealthforum.mentalhealthforum_backend.config.KeycloakProperties;
import com.mentalhealthforum.mentalhealthforum_backend.dto.*;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.FilterOption;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.UserFilterDto;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.FilterMetadata;
import com.mentalhealthforum.mentalhealthforum_backend.dto.filters.SortOption;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.ProfileVisibilityRecord;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.onboarding.OnboardingPolicy;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.KeycloakUserDto;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UpdateUserProfileRequest;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserInfoDto;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserResponse;
import com.mentalhealthforum.mentalhealthforum_backend.enums.*;
import com.mentalhealthforum.mentalhealthforum_backend.enums.listings.AppUserSortField;
import com.mentalhealthforum.mentalhealthforum_backend.exception.error.*;
import com.mentalhealthforum.mentalhealthforum_backend.repository.AdminInvitationRepository;
import com.mentalhealthforum.mentalhealthforum_backend.model.AppUserEntity;
import com.mentalhealthforum.mentalhealthforum_backend.repository.UserConnectRepository;
import com.mentalhealthforum.mentalhealthforum_backend.repository.VerificationTokenRepository;
import com.mentalhealthforum.mentalhealthforum_backend.service.*;
import com.mentalhealthforum.mentalhealthforum_backend.repository.AppUserRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.mentalhealthforum.mentalhealthforum_backend.utils.ChangeUtils.*;
import static com.mentalhealthforum.mentalhealthforum_backend.utils.PatchUtils.*;


@Service
public class AppUserServiceImpl implements AppUserService {

    private static final Logger log = LoggerFactory.getLogger(AppUserServiceImpl.class);

    private final AppUserRepository appUserRepository;
    private final KeycloakAdminManager adminManager;
    private final NovuService novuService;
    private final UserResponseMapper userResponseMapper;
    private final UserConnectRepository userConnectRepository;
    private final AdminInvitationService adminInvitationService;
    private final AdminInvitationRepository adminInvitationRepository;
    private final UserAuditService userAuditService;
    private final VerificationTokenRepository verificationTokenRepository;
    private final WebClient webClient;
    private final String userInfoUri;

    private record KeycloakExtraDetails(Set<String> roles, Set<String> groups) {}

    public AppUserServiceImpl(
            AppUserRepository appUserRepository,
            WebClient.Builder webClientBuilder,
            KeycloakProperties keycloakProperties,
            KeycloakAdminManager adminManager,
            NovuService novuService,
            UserResponseMapper userResponseMapper,
            UserConnectRepository userConnectRepository,
            AdminInvitationService adminInvitationService,
            AdminInvitationRepository adminInvitationRepository,
            UserAuditService userAuditService,
            VerificationTokenRepository verificationTokenRepository) {
        this.appUserRepository = appUserRepository;
        this.adminManager = adminManager;
        this.novuService = novuService;
        this.userResponseMapper = userResponseMapper;
        this.userConnectRepository = userConnectRepository;
        this.adminInvitationService = adminInvitationService;
        this.adminInvitationRepository = adminInvitationRepository;
        this.userAuditService = userAuditService;
        this.verificationTokenRepository = verificationTokenRepository;

        String authServerUrl = keycloakProperties.getAuthServerUrl();
        String realm = keycloakProperties.getRealm();
        this.userInfoUri = String.format("/realms/%s/protocol/openid-connect/userinfo", realm);
        this.webClient = webClientBuilder.baseUrl(authServerUrl).build();
    }

    @Override
    public Mono<AppUserEntity> syncUserViaAdminClient(KeycloakUserDto keycloakUserDto, ViewerContext viewerContext) {
        AppUserEntity userDetails = new AppUserEntity(
                keycloakUserDto.userId(),
                keycloakUserDto.email(),
                keycloakUserDto.username(),
                keycloakUserDto.firstName(),
                keycloakUserDto.lastName());

        return fetchKeycloakExtraDetails(keycloakUserDto.userId())
                .flatMap(details -> {
                    userDetails.setIsEnabled(keycloakUserDto.enabled());
                    userDetails.setDateJoined(keycloakUserDto.getCreatedInstant());
                    userDetails.setLastSyncedAt(Instant.now());
                    userDetails.setRoles(details.roles());
                    userDetails.setGroups(details.groups());

                    return appUserRepository.findAppUserByKeycloakId(userDetails.getKeycloakId().toString())
                            .flatMap(existingUser -> {
                                boolean localNeedsUpdate = false;
                                localNeedsUpdate |= setIfChanged(userDetails.getEmail(), existingUser.getEmail(), existingUser::setEmail);
                                localNeedsUpdate |= setIfChanged(userDetails.getUsername(), existingUser.getUsername(), existingUser::setUsername);
                                localNeedsUpdate |= setIfChanged(userDetails.getFirstName(), existingUser.getFirstName(), existingUser::setFirstName);
                                localNeedsUpdate |= setIfChanged(userDetails.getLastName(), existingUser.getLastName(), existingUser::setLastName);
                                localNeedsUpdate |= setIfChanged(userDetails.getIsEnabled(), existingUser.getIsEnabled(), existingUser::setIsEnabled);
                                localNeedsUpdate |= setIfChanged(userDetails.getRoles(), existingUser.getRoles(), existingUser::setRoles);
                                localNeedsUpdate |= setIfChanged(userDetails.getGroups(), existingUser.getGroups(), existingUser::setGroups);

                                if(!existingUser.isAdmin()){
                                    existingUser.disableMfa();
                                }

                                return localNeedsUpdate ? appUserRepository.save(existingUser) : Mono.just(existingUser);
                            })
                            .switchIfEmpty(Mono.defer(() ->
                                    isReadyForSyncing(keycloakUserDto)
                                            .flatMap(ready -> {
                                                if (!ready) {
                                                    log.debug("User {} not ready for sync", keycloakUserDto.userId());
                                                    return Mono.empty();
                                                }
                                                log.info("User {} transitioning to AppUserEntity", keycloakUserDto.userId());

                                                // Save user first
                                                return adminInvitationService.completeInvitation(UUID.fromString(keycloakUserDto.userId()))
                                                        .then(appUserRepository.save(userDetails))
                                                        // Then log sync (after save)
                                                        .flatMap(savedUser ->
                                                            userAuditService.logSynced(
                                                                    savedUser.getKeycloakId(),
                                                                    GroupPath.getPrimaryGroup(savedUser.getGroups()),
                                                                    null // performedBy = null (system action)
                                                            ).thenReturn(savedUser)
                                                        );
                                            })
                            ));
                })
                .flatMap(this::enrichWithPendingEmail);
    }

    @Deprecated
    public Mono<UserResponse> syncUserViaAPI(String accessToken) {
        return getKeycloakUserInfo(accessToken)
                .flatMap(this::findOrCreateUser)
                .map(userResponseMapper::toSelfResponse)
                .onErrorMap(e -> {
                    log.error("Error syncing with Keycloak: {}", e.getMessage(), e);
                    return new KeycloakSyncException("An error occurred while syncing user data.", e);
                });
    }

    private Mono<UserInfoDto> getKeycloakUserInfo(String accessToken) {
        return webClient.get()
                .uri(userInfoUri)
                .headers(headers -> headers.setBearerAuth(accessToken))
                .retrieve()
                .onStatus(HttpStatusCode::isError, response ->
                        response.bodyToMono(String.class)
                                .doOnNext(body -> log.warn("Keycloak Profile Sync Failed ({}): {}", response.statusCode(), body))
                                .flatMap(body -> Mono.error(new KeycloakSyncException("Profile Sync failed. " + body)))
                )
                .bodyToMono(UserInfoDto.class)
                .doOnNext(userInfo -> log.info("Keycloak user info received: {}", userInfo))
                .doOnError(e -> log.error("Error fetching keycloak user info: {}", e.getMessage(), e));
    }

    private Mono<AppUserEntity> findOrCreateUser(UserInfoDto userInfoDto) {
        return appUserRepository.findAppUserByKeycloakId(userInfoDto.keycloakId())
                .flatMap(existingUser -> {
                    existingUser.setEmail(userInfoDto.email());
                    existingUser.setUsername(userInfoDto.preferredUsername());
                    existingUser.setFirstName(userInfoDto.givenName());
                    existingUser.setLastName(userInfoDto.familyName());
                    return appUserRepository.save(existingUser);
                })
                .switchIfEmpty(Mono.defer(() -> {
                    AppUserEntity newAppUser = new AppUserEntity(
                            userInfoDto.keycloakId(),
                            userInfoDto.email(),
                            userInfoDto.preferredUsername(),
                            userInfoDto.givenName(),
                            userInfoDto.familyName()
                    );
                    newAppUser.setBio(generateDefaultBio(userInfoDto.givenName(), userInfoDto.familyName()));
                    return appUserRepository.save(newAppUser);
                }));
    }

    @Override
    @Deprecated
    public Mono<UserResponse> getAppUserWithContext(String userId, ViewerContext viewerContext) {
        return appUserRepository.findAppUserByKeycloakId(userId)
                .switchIfEmpty(Mono.error(new UserDoesNotExistException()))
                .flatMap(appUser -> {
                    if (viewerContext.isAdmin()) {
                        return Mono.fromCallable(() -> adminManager.getUserRealmRoles(appUser.getKeycloakId().toString()))
                                .subscribeOn(Schedulers.boundedElastic())
                                .map(HashSet::new)
                                .doOnNext(appUser::setRoles)
                                .thenReturn(appUser);
                    }
                    return Mono.just(appUser);
                })
                .flatMap(this::enrichWithPendingEmail)
                .flatMap(appUser -> enrichSingleUserWithData(appUser, viewerContext));
    }

    @Override
    public Mono<UserResponse> getAppUserWithContext(KeycloakUserDto keycloakUserDto, ViewerContext viewerContext) {
        return syncUserViaAdminClient(keycloakUserDto, viewerContext)
                .switchIfEmpty(Mono.error(new ApiException(
                        "User profile not available.",
                        ErrorCode.USER_NOT_SYNCED
                )))
                .flatMap(appUser -> enrichSingleUserWithData(appUser, viewerContext));

    }

    @Override
    public Mono<PaginatedResponse<UserResponse>> getActiveAppUsersWithContext(
            int page, int size, boolean currentUserFirst,
            Boolean isConnected,
            RealmRole[] role,
            GroupPath[] groups,
            String search,
            AppUserSortField sortBy,
            String sortDirection,
            ViewerContext viewerContext) {
        return executeGetAppUsersQuery(page, size, currentUserFirst, true, isConnected, role, groups, null, search, sortBy, sortDirection, viewerContext);
    }

    @Override
    public Mono<PaginatedResponse<UserResponse>> getAllAppUsersWithContext(
            int page, int size, boolean currentUserFirst,
            Boolean isActive,
            Boolean isConnected,
            RealmRole[] role,
            GroupPath[] groups,
            Boolean isEnabled,
            String search,
            AppUserSortField sortBy,
            String sortDirection,
            ViewerContext viewerContext) {
        return ModerationAction.USER_VIEW_INACTIVE.checkPermission(viewerContext)
                .then(executeGetAppUsersQuery(page, size, currentUserFirst, isActive, isConnected, role, groups, isEnabled, search, sortBy, sortDirection, viewerContext));
    }

    @Override
    public Mono<Void> updateLocalEmail(String userId, String newEmail) {
        return appUserRepository.findAppUserByKeycloakId(userId)
                .switchIfEmpty(Mono.error(new UserDoesNotExistException()))
                .flatMap(appUser -> {
                    boolean localEmailNeedsUpdate = setIfChangedStrict(newEmail, appUser.getEmail(), appUser::setEmail);
                    return localEmailNeedsUpdate ? appUserRepository.save(appUser) : Mono.just(appUser);
                })
                .doOnSuccess(user -> log.info("Successfully synced local email for user: {}", userId))
                .then();
    }

    @Override
    public Mono<UserResponse> updateLocalProfile(String userId, ViewerContext viewerContext, UpdateUserProfileRequest request) {
        return appUserRepository.findAppUserByKeycloakId(userId)
                .switchIfEmpty(Mono.error(new UserDoesNotExistException()))
                .flatMap(appUser -> {
                    if (!viewerContext.getUserId().equals(userId)) {
                        return Mono.error(new InsufficientPermissionException("Forbidden: Cannot update another user's profile."));
                    }

                    boolean localNeedsUpdate = false;

                    // Strict Identity Updates (Ignore explicit JSON nulls or omitted fields for critical fields)
                    localNeedsUpdate |= patchStrict(request.getFirstName(), appUser.getFirstName(), appUser::setFirstName);
                    localNeedsUpdate |= patchStrict(request.getLastName(), appUser.getLastName(), appUser::setLastName);

                    // Permissive Application Updates (Explicit JSON null clears out the DB entry; omitted is skipped)
                    localNeedsUpdate |= patchAllowNull(request.getDisplayName(), appUser.displayName(), appUser::setDisplayName);
                    localNeedsUpdate |= patchAllowNull(request.getBio(), appUser.bio(), appUser::setBio);
                    localNeedsUpdate |= patchAllowNull(request.getAvatarUrl(), appUser.getAvatarUrl(), appUser::setAvatarUrl);
                    localNeedsUpdate |= patchAllowNull(request.getTimezone(), appUser.timezone(), appUser::setTimezone);
                    localNeedsUpdate |= patchAllowNull(request.getProfileVisibility(), appUser.getProfileVisibility(), appUser::setProfileVisibility);

                    return (localNeedsUpdate ? appUserRepository.save(appUser) : Mono.just(appUser))
                            .flatMap(savedUser -> {

                                boolean novuNeedsUpdate = false;

                                // Check downstream notifications syncing targets against the freshly resolved database entity
                                novuNeedsUpdate |= patchStrict(request.getFirstName(), appUser.getFirstName(), appUser::setFirstName);
                                novuNeedsUpdate |= patchStrict(request.getLastName(), appUser.getLastName(), appUser::setLastName);
                                novuNeedsUpdate |= patchAllowNull(request.getAvatarUrl(), appUser.getAvatarUrl(), appUser::setAvatarUrl);

                                Mono<Void> novuUpdate = novuNeedsUpdate
                                        ? novuService.upsertSubscriber(savedUser.toNovuSubscriberRequest())
                                        : Mono.empty();

                                return novuUpdate
                                        .thenReturn(savedUser);
                            });

                })
                .flatMap(this::enrichWithPendingEmail)
                .flatMap(appUser -> enrichSingleUserWithData(appUser, viewerContext));
    }

    @Deprecated
    private String generateDefaultBio(String firstName, String lastName) {
        if (firstName != null && lastName != null) {
            return String.format("Hi, I'm %s %s. I'm here to connect, learn and grow. Let's support each other!", firstName, lastName);
        }
        return "Hi, I'm here to connect, learn and grow. Let's support each other!";
    }

    private Mono<Boolean> isReadyForSyncing(KeycloakUserDto keycloakUserDto) {
        return adminInvitationRepository.findByKeycloakId(UUID.fromString(keycloakUserDto.userId()))
                .map(adminInvitation -> {
                    boolean emailVerified = keycloakUserDto.emailVerified();
                    boolean awaitingProfileCompletion = adminInvitation.getCurrentStage() == OnboardingStage.AWAITING_PROFILE_COMPLETION;
                    boolean validGroupAssigned = adminInvitation.hasValidPendingGroup();

                    if(!validGroupAssigned){
                        log.error("Pending user {} has improper group {} — cannot sync until corrected", keycloakUserDto.userId(), adminInvitation.getPrimaryGroupOrNull());
                    }

                    return  emailVerified && awaitingProfileCompletion && validGroupAssigned;
                })
                .defaultIfEmpty(keycloakUserDto.emailVerified());
    }

    private Mono<UpdateUserProfileRequest> validateOnboardingPolicy(UpdateUserProfileRequest request, ViewerContext viewerContext) {
        OnboardingPolicy.Result result = viewerContext.checkOnboardingPolicy(request);
        if (!result.isSatisfied()) {
            return Mono.error(new OnboardingPolicyViolationException(result.violations()));
        }
        return Mono.just(request);
    }

    @Deprecated
    private Mono<Void> evaluateOnboardingPolicyCompliance(AppUserEntity appUser) {
        return Mono.fromRunnable(() -> {
            String userId = String.valueOf(appUser.getKeycloakId());

            if(appUser.isOnboarding()){
                adminManager.assignInternalRole(userId, InternalRole.ONBOARDING);
            } else {
                adminManager.removeInternalRole(userId, InternalRole.ONBOARDING);
            }
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    private Mono<KeycloakExtraDetails> fetchKeycloakExtraDetails(String userId) {
        return Mono.fromCallable(() -> {
            List<String> roles = adminManager.getUserRealmRolesFromGroups(userId);
            List<String> groups = adminManager.getUserGroups(userId);
            return new KeycloakExtraDetails(new HashSet<>(roles), new HashSet<>(groups));
        }).subscribeOn(Schedulers.boundedElastic());
    }

    private Mono<AppUserEntity> enrichWithPendingEmail(AppUserEntity appUser) {
        if (appUser.getEmail() == null) {
            return Mono.just(appUser);
        }
        return verificationTokenRepository.findByEmailAndType(appUser.getEmail(), VerificationType.APP_USER)
                .map(verificationToken -> {
                    appUser.setPendingEmail(verificationToken.getNewValue());
                    return appUser;
                })
                .defaultIfEmpty(appUser);
    }

    private Mono<PaginatedResponse<UserResponse>> executeGetAppUsersQuery(
            int page, int size, boolean currentUserFirst,
            Boolean isActive,
            Boolean isConnected,
            RealmRole[] roles,
            GroupPath[] groups,
            Boolean isEnabled,
            String search,
            AppUserSortField sortBy,
            String sortDirection,
            ViewerContext viewerContext) {

        if (page < 0 || size <= 0) {
            throw new InvalidPaginationException();
        }

        int offset = page * size;

        UUID viewerId = UUID.fromString(viewerContext.getUserId());

        String[] effectiveRoles = RealmRole.toRoleNames(roles);
        String[] effectiveGroups = GroupPath.toPaths(groups);

        String effectiveSearch = (search == null || search.trim().isEmpty()) ? null : search.trim();

        AppUserSortField sortByField = sortBy != null ? sortBy : AppUserSortField.DEFAULT;
        String normalizedDirection = sortByField.determineSortDirection(sortDirection);

        boolean applyCurrentUserFirst = currentUserFirst && page == 0;

        Flux<AppUserEntity> appUsersFlux = appUserRepository.findAppUsersPaginated(
                isActive, effectiveRoles, effectiveGroups, isEnabled,
                viewerId, applyCurrentUserFirst,
                isConnected, effectiveSearch,
                sortByField.getValue(), normalizedDirection,
                size, offset);

        Mono<Long> totalCount = appUserRepository.countAppUsersWithFilters(
                isActive, effectiveRoles, effectiveGroups, isEnabled,
                viewerId,
                isConnected, effectiveSearch);

        return Mono.zip(appUsersFlux.collectList(), totalCount)
                .flatMap(tuple -> {
                    List<AppUserEntity> appUsers = tuple.getT1();
                    long total = tuple.getT2();

                    if (appUsers.isEmpty()) {
                        FilterMetadata<Object> filters = FilterMetadata.builder()
                                .sortOptions(getUserSortOptions())
                                .build();
                        return Mono.just(new PaginatedResponse<>(List.of(), page, size, total, filters));
                    }

                    return enrichAppUsersWithBatchData(appUsers, viewerContext)
                            .map(enrichedUserData -> {

                                FilterMetadata<UserFilterDto> filters = buildUserFilters(enrichedUserData);

                                return new PaginatedResponse<>(enrichedUserData.responses, page, size, total, filters);
                            });
                });

    }

    private Mono<UserResponse> enrichSingleUserWithData(AppUserEntity targetUser, ViewerContext viewerContext) {

        Mono<Boolean> connectionMono;

        UUID viewerId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();


        UUID targetId = targetUser.getKeycloakId();
        if (viewerId.equals(targetId)) {
            connectionMono = Mono.just(false);
        } else {
            connectionMono = userConnectRepository.areConnected(viewerId, targetId).defaultIfEmpty(false);
        }

        Mono<Boolean> profileVisibilityMono = appUserRepository.isProfileVisible(
                        targetId, viewerId, isAdmin, isModeratorOrAdmin
                );

        return Mono.zip(
                connectionMono,
                profileVisibilityMono
        ).map(tuple -> {
            Boolean isConnected = tuple.getT1();
            Boolean isProfileVisible =  tuple.getT2();

            targetUser.setIsConnected(isConnected);
            targetUser.setIsProfileVisible(isProfileVisible);
            return userResponseMapper.mapUserBasedOnContext(targetUser, viewerContext);
        });
    }

    private Mono<EnrichedUserData> enrichAppUsersWithBatchData(
            List<AppUserEntity> appUsers,
            ViewerContext viewerContext) {

        if(appUsers.isEmpty()){
            return Mono.just(new EnrichedUserData(
                    List.of(),
                    List.of()
            ));
        }
        
        UUID viewerId = UUID.fromString(viewerContext.getUserId());
        boolean isAdmin = viewerContext.isAdmin();
        boolean isModeratorOrAdmin = viewerContext.isModeratorOrAdmin();

        List<UUID> targetIds = appUsers.stream()
                .map(AppUserEntity::getKeycloakId)
                .toList();

        Mono<List<UUID>> connectionMono = targetIds.isEmpty()
                ? Mono.just(List.of())
                : userConnectRepository.findConnectedUserIds(viewerId, targetIds)
                    .collectList()
                  .defaultIfEmpty(List.of());

        Mono<Map<UUID, Boolean>> profileVisibilityMono = targetIds.isEmpty()
                ? Mono.just(Map.of())
                : appUserRepository.checkProfileVisibilityBatch(
                        targetIds, viewerId, isAdmin, isModeratorOrAdmin
                    ).collectMap(ProfileVisibilityRecord::user_id, ProfileVisibilityRecord::visible);

        return Mono.zip(connectionMono, profileVisibilityMono)
                .map(tuple -> {
                    Set<UUID> connectedSet = new HashSet<>(tuple.getT1());
                    Map<UUID, Boolean> profileVisibilityMap = tuple.getT2();

                    List<UserResponse> responses =  appUsers.stream()
                            .map(targetUser -> {
                                targetUser.setIsConnected(connectedSet.contains(targetUser.getKeycloakId()));
                                targetUser.setIsProfileVisible(profileVisibilityMap.getOrDefault(targetUser.getKeycloakId(), null));

                                return userResponseMapper.mapUserBasedOnContext(targetUser, viewerContext);
                            })
                            .toList();

                    return new EnrichedUserData(responses, appUsers);

                });

    }

    private record EnrichedUserData(
            List<UserResponse> responses,
            List<AppUserEntity> appUsers
    ){}

    private FilterMetadata<UserFilterDto> buildUserFilters(EnrichedUserData data){
        // Build role options
        Map<RealmRole, Long> roleCounts = data.appUsers().stream()
                .flatMap(record -> record.getRoles().stream())
                .map(RealmRole::fromRoleName)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(
                        Function.identity(),
                        Collectors.counting()
                ));

        List<FilterOption> roleOptions = Arrays.stream(RealmRole.values())
                .map(role -> FilterOption.ofEnum(
                        role.getDisplayName(),
                        role.name(),
                        role.getRoleDescription(),
                        roleCounts.getOrDefault(role, 0L)))
                .filter(option -> option.getCount() > 0)
                .toList();

        // Build group options
        Map<GroupPath, Long> groupCounts = data.appUsers().stream()
                .flatMap(record -> record.getGroups().stream())
                .map(GroupPath::fromPath)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(
                        Function.identity(),
                        Collectors.counting()
                ));

        List<FilterOption> groupOptions = Arrays.stream(GroupPath.values())
                .map(group -> FilterOption.ofEnum(
                        group.getDisplayName(),
                        group.name(),
                        group.getDescription(),
                        groupCounts.getOrDefault(group, 0L)))
                .filter(option -> option.getCount() > 0)
                .toList();

        UserFilterDto userFilters = UserFilterDto.builder()
                .roles(roleOptions)
                .groups(groupOptions)
                .build();

        return FilterMetadata.<UserFilterDto>builder()
                .filters(userFilters)
                .sortOptions(getUserSortOptions())
                .build();

    }

    private List<SortOption> getUserSortOptions() {
        return Arrays.stream(AppUserSortField.values())
                .map(AppUserSortField::toSortOption)
                .toList();
    }
}