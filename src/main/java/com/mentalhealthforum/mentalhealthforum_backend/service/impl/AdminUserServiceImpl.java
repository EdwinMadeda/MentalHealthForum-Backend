package com.mentalhealthforum.mentalhealthforum_backend.service.impl;

import com.mentalhealthforum.mentalhealthforum_backend.contants.AppConstants;
import com.mentalhealthforum.mentalhealthforum_backend.dto.*;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser.*;
import com.mentalhealthforum.mentalhealthforum_backend.dto.novu.AdminInvitePayload;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.KeycloakUserDto;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserResponse;
import com.mentalhealthforum.mentalhealthforum_backend.enums.*;
import com.mentalhealthforum.mentalhealthforum_backend.exception.error.*;
import com.mentalhealthforum.mentalhealthforum_backend.repository.AdminInvitationRepository;
import com.mentalhealthforum.mentalhealthforum_backend.repository.AppUserRepository;
import com.mentalhealthforum.mentalhealthforum_backend.service.*;
import org.keycloak.representations.idm.UserRepresentation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.mentalhealthforum.mentalhealthforum_backend.utils.ChangeUtils.*;
import static com.mentalhealthforum.mentalhealthforum_backend.utils.NormalizeUtils.normalizeUnicode;

/**
 * Administrative user management service implementing the complete security model.

 * ============================================================
 * SYSTEM RULES (Enforced by this service)
 * ============================================================

 * 1. HIERARCHY & STATE TRANSITIONS (SYNCED USERS ONLY)
 *    1.1 Canonical Chain: MEMBERS_NEW → MEMBERS_ACTIVE → MEMBERS_TRUSTED →
 *                          MODERATORS_PEER → MODERATORS_PROFESSIONAL →
 *                          ADMINISTRATORS → SUPER_ADMINISTRATORS
 *    1.2 Single-Step Only: Promotions AND demotions must move exactly one level at a time.
 *    1.3 Professional Exception: Direct assignment to MODERATORS_PROFESSIONAL is allowed
 *        from ANY LOWER tier (PROMOTION ONLY). Demotion to MODERATORS_PROFESSIONAL
 *        from higher tiers (ADMINISTRATORS, SUPER_ADMINISTRATORS) is NOT allowed.

 *    1.4 Admin to Moderator Peer Demotion Exception: Administrators CAN demote directly
 *        to MODERATORS_PEER, skipping MODERATORS_PROFESSIONAL. This is because
 *        MODERATORS_PROFESSIONAL is a special professional/external credential role,
 *        not part of the natural progression path for administrators.

 *        SUPER_ADMINISTRATORS can only demote one level at a time (no skipping).
 *        They must go through ADMINISTRATORS first.

 * 2. SELF-MODIFICATION RESTRICTIONS (SYNCED USERS ONLY)
 *    2.1 Superadmins: Cannot promote or disable themselves. Can demote themselves
 *        (subject to system integrity rule 4.1 — last superadmin cannot be removed).
 *    2.2 Regular Admins: Cannot promote or disable themselves. Can demote themselves.
 *    2.3 Moderators: Self-modification rules deferred. (currently retain default capabilities).

 * 3. PEER PROTECTION (SYNCED USERS ONLY)
 *    3.1 Superadmins cannot modify other superadmins (self-demotion is exempt).
 *    3.2 Admins cannot modify other admins (self-demotion is exempt).
 *    3.3 Moderators: Peer modification limits deferred (currently lack admin permissions).

 * 4. SYSTEM INTEGRITY (SYNCED USERS ONLY)
 *    4.1 At least one active superadmin must exist at all times.
 *    4.2 Last remaining superadmin becomes completely immutable — cannot be demoted
 *        (even by self-demotion) or disabled. This is enforced by the last-user safeguard.

 * 5. CREATION & INVITE MANAGEMENT (PENDING USERS ONLY)
 *    5.1 New users only: MEMBERS_NEW or MODERATORS_PROFESSIONAL.
 *    5.2 Reissue/Update Pending: Can freely move between MEMBERS_NEW and MODERATORS_PROFESSIONAL.
 *    5.3 Pending users cannot be assigned administrative tiers.
 *    5.4 Correction: Admin/Superadmin can correct improperly assigned admin tiers back to allowed pending groups.
 *    5.5 Revocation: Any pending user (verified or unverified) can have their invitation revoked.
 *        Verification status does not affect revocability; the user is still in the lobby until onboarded.

 * 6. DEFERRED BEHAVIORS
 *    6.1 First-user auto-promotion to superadmin is deferred.

 * 7. GROUP ASSIGNMENT PERMISSIONS
 *    7.1 Only superadmins can directly assign MODERATORS_PROFESSIONAL during creation, reissue,
 *        or pending updates.
 *    7.2 Regular admins CAN promote synced users to MODERATORS_PROFESSIONAL following
 *        Rule 1.2 (one level up from MODERATORS_PEER).
 *    7.3 Only superadmins can assign ADMINISTRATORS or SUPER_ADMINISTRATORS.

 * 8. ADMINISTRATIVE CORRECTION (SYNCED USERS ONLY)
 *    8.1 Superadmin-only operation that bypasses Rule 1.2 (single-step) to
 *        correct improperly-assigned admin-tier users. Deliberately bypasses
 *        ONLY hierarchy progression — all other rules still apply.
 *    8.2 Target group constraints: strictly below current group, non-admin tier
 *        (not ADMINISTRATORS or SUPER_ADMINISTRATORS), not reachable via standard
 *        transition. The "not standard-reachable" constraint prevents overlap
 *        with the standard endpoint (which supports Model A relabeled transitions).
 *    8.3 All other rules apply: self-modification (self-correction blocked outright,
 *        unlike standard self-demotion), peer protection (Rules 3.1, 3.2),
 *        superadmin protection, group assignment permissions (Rules 7.2, 7.3),
 *        last-superadmin safeguard (Rules 4.1, 4.2).
 *    8.4 Requires a reason key (UserAuditReasonKey) and explicit acknowledgment
 *        (acknowledged: true). Reason must be GROUP_CHANGED-typed.
 *    8.5 Logs as GROUP_CHANGED with the selected reason, regardless of target group.
 *        The selected reason determines the "why," not the action type.

 * ============================================================
 * RULE MAPPINGS BY OPERATION
 * ============================================================

 * CREATE USER           → Rules 5.1, 7.1
 * REISSUE INVITATION    → Rules 5.2, 5.3, 5.4, 7.1
 * UPDATE PENDING INVITE → Rules 5.3, 5.4, 7.1
 * UPDATE SYNCED USER    → Rules 1.1, 1.2, 1.3, 2.1, 2.2, 3.1, 3.2, 4.1, 4.2, 7.2, 7.3
 * REVOKE INVITATION     → Rule 5.5 (pending users only; verification status irrelevant)
 * ADMINISTRATIVE CORRECTION → Rules 8.1–8.4 (correction-specific), plus all
 *                              SYNCED-user rules EXCEPT 1.2 (hierarchy progression)

 * ============================================================
 * VALIDATION FLOW
 * ============================================================
 * STANDARD MODIFICATIONS go through validateSyncedUserModification(), which enforces:
 *   1. Self-modification checks (Rules 2.1, 2.2) — self-promotion blocked,
 *      self-demotion allowed, self-disable blocked
 *   2. Same-level protection (Rules 3.1, 3.2)
 *   3. Superadmin protection
 *   4. Hierarchy progression (Rules 1.1, 1.2, 1.3)
 *   5. Group assignment permissions (Rules 7.2, 7.3)
 *   6. System integrity (Rules 4.1, 4.2) — last superadmin safeguard

 * ADMINISTRATIVE CORRECTIONS go through validateSyncedUserAdministrativeCorrection(),
 * which enforces the same rules EXCEPT hierarchy progression (Rules 1.1, 1.2, 1.3),
 * plus the correction-specific constraints from Rule 8.2.
 */

@Service
public class AdminUserServiceImpl implements AdminUserService {

    private static final Logger log = LoggerFactory.getLogger(AdminUserServiceImpl.class);

    private final KeycloakAdminManager adminManager;
    private final KeycloakUserDtoMapper keycloakUserDtoMapper;
    private final VerificationService verificationService;
    private final NovuService novuService;
    private final AdminInvitationService adminInvitationService;
    private final AdminInvitationRepository adminInvitationRepository;
    private final AppUserRepository appUserRepository;
    private final AppUserService appUserService;
    private final UserAuditService userAuditService;

    // Internal context carrier for the admin user assembly line.
    // Used to pass data through the reactive pipeline without losing context.
    private record AdminUserContext(
            String userId,
            String username,
            String email,
            String firstName,
            String tempPassword,
            String oldGroupPath,
            String newGroupPath,
            boolean sendInvitationEmail
    ) {}

    public AdminUserServiceImpl(
            KeycloakAdminManager adminManager,
            KeycloakUserDtoMapper keycloakUserDtoMapper,
            VerificationService verificationService,
            NovuService novuService,
            AdminInvitationService adminInvitationService,
            AdminInvitationRepository adminInvitationRepository,
            AppUserRepository appUserRepository, AppUserService appUserService,
            UserAuditService userAuditService) {
        this.adminManager = adminManager;
        this.keycloakUserDtoMapper = keycloakUserDtoMapper;
        this.verificationService = verificationService;
        this.novuService = novuService;
        this.adminInvitationService = adminInvitationService;
        this.adminInvitationRepository = adminInvitationRepository;
        this.appUserRepository = appUserRepository;
        this.appUserService = appUserService;
        this.userAuditService = userAuditService;
    }

    /**
     * Creates a new user as an administrator.
     * <p>
     * Different from self-registration:
     * - Auto-generates password (admin doesn't know user's password)
     * - Sets pending actions for onboarding (email verification, password reset, etc.)
     * - Allows explicit group assignment (not default /members/new)
     * - Optionally sends invitation email
     *
     * <p><b>Rules Applied:</b> Rule 5.1 only
     * <p>Allowed groups: MEMBERS_NEW or MODERATORS_PROFESSIONAL
     */
    @Override
    public Mono<OperationResponse<AdminCreateUserResponse>> createUserAsAdmin(
            AdminCreateUserRequest request,
            ViewerContext viewerContext) {
        return Mono.fromCallable(() -> {
                    // Normalize and validate inputs
                    String email = request.email().trim().toLowerCase();
                    String firstName = request.firstName().trim();
                    String lastName = request.lastName().trim();

                    // Generate username (auto-generate if not provided)
                    String username = request.username() != null ?
                            request.username().trim() :
                            generateUsername(firstName, lastName);

                    // Generate secure temporary password
                    String temporaryPassword = generateTemporaryPassword();

                    // Validate uniqueness (same as self-registration)
                    if (adminManager.findUserByEmail(email).isPresent()) {
                        throw new UserExistsException("An account already exists for this email.");
                    }

                    // Handle duplicate username by adding random suffix
                    if (adminManager.findUserByUsername(username).isPresent()) {
                        username = "%s.%d".formatted(username, ThreadLocalRandom.current().nextInt(100, 199));
                    }

                    // Security: RULE 5.1: New users only: MEMBERS_NEW or MODERATORS_PROFESSIONAL
                    validateNewInviteGroup(request.group(), viewerContext);
                    
                    // Create password credential
                    var passwordCred = adminManager.createPasswordCredential(temporaryPassword);

                    // Build user representation with pending actions
                    UserRepresentation userRep = new UserRepresentation();
                    userRep.setEnabled(true);
                    userRep.setUsername(username);
                    userRep.setEmail(email);
                    userRep.setFirstName(firstName);
                    userRep.setLastName(lastName);
                    userRep.setCredentials(List.of(passwordCred));
                    userRep.setEmailVerified(false); // Admin-created users need to verify
                    userRep.setRequiredActions(determineRequiredActions(request.group()));

                    // Create user in Keycloak
                    String userId = adminManager.createUser(userRep);

                    // Assign to specified group (not default /members/new)
                    adminManager.assignUserToGroup(userId, request.group());

                    // Package context for downstream processing
                    return new AdminUserContext(
                            userId,
                            username,
                            email,
                            firstName,
                            temporaryPassword,
                            null,
                            request.group().getPath(),
                            request.sendInvitationEmail()
                    );
                })
                .subscribeOn(Schedulers.boundedElastic())
                // Create invitation in local database
                .flatMap(ctx -> Mono.fromCallable(() -> adminManager.findUserByUserId(ctx.userId)
                                .map(keycloakUserDtoMapper::mapToKeycloakUserDto)
                                .orElseThrow(() -> new UserDoesNotExistException("Failed to retrieve created user")))
                        .subscribeOn(Schedulers.boundedElastic())
                        .flatMap(keycloakUserDto ->
                                adminInvitationService.createInvitation(keycloakUserDto, viewerContext.getUserId()))
                        .thenReturn(ctx))
                // Handle email invitation flow
                .flatMap(this::handleInvitationFlow)
                .flatMap(adminCreateUserResponse -> {
                    UUID userId = UUID.fromString(adminCreateUserResponse.userId());
                    UUID performedBy =  UUID.fromString(viewerContext.getUserId());
                    return userAuditService.logUserCreated(
                            userId,
                            request.group(),
                           performedBy
                    ).thenReturn(adminCreateUserResponse);
                })
                .flatMap(adminCreateUserResponse ->
                                getGroupsAndActions(GroupContext.REISSUE, adminCreateUserResponse.userId(), viewerContext)
                                    .flatMap(groupsAndActions -> {
                                        return  userAuditService.getRecentUserHistory(UUID.fromString(adminCreateUserResponse.userId()), viewerContext)
                                                .collectList()
                                                .map(history ->
                                                        new OperationResponse<>(
                                                                adminCreateUserResponse,
                                                                groupsAndActions,
                                                                GroupContext.REISSUE.toDetail(),
                                                                "User created and pending. Once they verify their email, you can update their pending status.",
                                                                history
                                                        )
                                                );
                                            }
                                    )
                );
    }

    /**
     * Reissues an admin invitation for a pending user.
     * Used when:
     * - The original invitation expired
     * - The user needs a new temporary password
     * - The admin wants to resend the invite with another email
     */
    @Override
    public Mono<OperationResponse<AdminCreateUserResponse>> reissueAdminInvitation(String userId, ReissueInvitationRequest request, ViewerContext viewerContext) {
        UUID userUUID = UUID.fromString(userId);
        String email = request.email().trim().toLowerCase();


        // Validate reason if required
        validateReasonProvided(
                request.reasonKey(),
                request.customReason(),
                "invitation reissue"
        );

        // Validate reason matches action if template provided
        validateReasonMatchesAction(
                request.reasonKey(),
                Set.of(UserAuditAction.INVITE_REISSUED),
                null,    // no current-group constraint in REISSUE context
                request.group(),
                GroupContext.REISSUE
        );

        return Mono.fromCallable(() -> adminManager.findUserByUserId(userId)
                                .orElseThrow(UserDoesNotExistException::new))
                        .subscribeOn(Schedulers.boundedElastic())
                .flatMap(userRep-> {
                    // Only check email uniqueness if it's actually changing
                    if(email.trim().equalsIgnoreCase(userRep.getEmail())){
                        return Mono.just(userRep);
                    }

                    return Mono.fromCallable(()-> adminManager.findUserByEmail(email))
                            .subscribeOn(Schedulers.boundedElastic())
                            .flatMap(existingUser -> {
                                if(existingUser.isPresent()){
                                    return Mono.error(new UserDoesNotExistException("This email already belongs to another user."));
                                }
                                return Mono.just(userRep);
                            });
                })
                .zipWith(appUserRepository.existsByKeycloakId(userUUID))
                .flatMap(tuple -> {
                    UserRepresentation userRep = tuple.getT1();
                    boolean inAppUsers = tuple.getT2();

                    // Cannot reissue for already synced users
                    if (inAppUsers) {
                        throw new UserAlreadyActiveException();
                    }

                    // Cannot reissue for already verified users
                    if (Boolean.TRUE.equals(userRep.isEmailVerified())) {
                        throw new InvitationAlreadyVerifiedException();
                    }

                    // Security check: RULES 5.2, 5.3, 5.4, 7.1: Validate pending group transition
                    return  validatePendingInviteGroupTransition(userId, request.group(),  viewerContext, GroupContext.REISSUE)
                            .thenReturn(userRep);
                })
                .flatMap(userRep -> Mono.fromCallable(() -> {
                    // Check if email is being changed
                    boolean isEmailChanged = setIfChangedStrict(
                            email,
                            userRep.getEmail(),
                            userRep::setEmail
                    );

                    // Capture OLD group BEFORE any updates
                    String oldGroupPath = adminManager.getUserPrimaryGroupPath(userRep.getId());

                    // Update group if changed
                    if (request.group() != null) {
                        adminManager.assignUserToGroup(userId, request.group());
                    }


                    // Update Keycloak if email changed
                    if (isEmailChanged) {
                        adminManager.updateUser(userRep);
                    }

                    // Generate fresh temporary password
                    String newTempPassword = generateTemporaryPassword();
                    adminManager.resetPassword(userRep.getId(), newTempPassword);

                    // Fetch NEW group path AFTER update
                    String newGroupPath = adminManager.getUserPrimaryGroupPath(userRep.getId());

                    return new AdminUserContext(
                            userRep.getId(),
                            userRep.getUsername(),
                            userRep.getEmail(),
                            userRep.getFirstName(),
                            newTempPassword,
                            oldGroupPath,
                            newGroupPath,
                            request.sendInvitationEmail()
                    );
                }).subscribeOn(Schedulers.boundedElastic()))
                // Update invitation in local database
                .flatMap(ctx -> Mono.fromCallable(() -> adminManager.findUserByUserId(ctx.userId)
                                .map(keycloakUserDtoMapper::mapToKeycloakUserDto)
                                .orElseThrow(() -> new UserDoesNotExistException("Failed to retrieve user")))
                        .subscribeOn(Schedulers.boundedElastic())
                        .flatMap(keycloakUserDto -> adminInvitationService.updateInvitation(keycloakUserDto, viewerContext))
                        .thenReturn(ctx))
                // Reset invitation flags so the new temp password works
                .flatMap(ctx -> adminInvitationRepository.findByKeycloakId(UUID.fromString(ctx.userId))
                        .flatMap(adminInvitation -> {
                            adminInvitation.setIsInitialLogin(true);
                            adminInvitation.setCurrentStage(OnboardingStage.AWAITING_VERIFICATION);
                            adminInvitation.resetExpiry();
                            return adminInvitationRepository.save(adminInvitation);
                        })
                        .thenReturn(ctx)
                        // Send invitation email
                        .flatMap(this::handleInvitationFlow)
                        .flatMap(adminCreateUserResponse -> {
                            UUID performedBy = UUID.fromString(viewerContext.getUserId());

                            GroupPath oldGroup = GroupPath.fromPath(ctx.oldGroupPath);
                            GroupPath newGroup = GroupPath.fromPath(ctx.newGroupPath);

                            if(oldGroup != null && oldGroup.equals(newGroup)){
                                oldGroup = null;
                                newGroup = null;
                            }

                            return userAuditService.logInviteReissued(
                                    userUUID,
                                    oldGroup,
                                    newGroup,
                                    performedBy,
                                    request.reasonKey(),
                                    request.customReason()
                            ).thenReturn(adminCreateUserResponse);
                        })
                        .flatMap(adminCreateUserResponse ->
                                getGroupsAndActions(GroupContext.REISSUE, adminCreateUserResponse.userId(), viewerContext)
                                        .flatMap(groupsAndActions -> {
                                            return userAuditService.getRecentUserHistory(userUUID, viewerContext)
                                                    .collectList()
                                                    .map(history ->
                                                            new OperationResponse<>(
                                                                    adminCreateUserResponse,
                                                                    groupsAndActions,
                                                                    GroupContext.REISSUE.toDetail(),
                                                                    "Invitation reissued. Once the user verifies their email, you can update their pending status.",
                                                                    history
                                                            )
                                                    );
                                                }
                                        )
                        )
                );

    }

    /**
     * Updates a pending admin invitation.
     * Used for users still in the onboarding lobby (not yet synced to app_users).
     */
    @Override
    public Mono<OperationResponse<PendingAdminInviteResponse>> updatePendingAdminInvite(String userId, UpdatePendingAdminInviteRequest request, ViewerContext viewerContext) {
        UUID userUUID = UUID.fromString(userId);

        return appUserRepository.existsByKeycloakId(userUUID)
                .flatMap(inAppUsers -> {
                    // If user is already synced, use the synced user endpoint instead
                    if (inAppUsers) {
                        return Mono.error(
                                new ApiException("User is already synced: Use 'Update Synced User' instead",
                                        ErrorCode.VALIDATION_FAILED
                                ));
                    }

                    // Check if they're in the lobby
                    return adminInvitationRepository.findByKeycloakId(userUUID)
                            .switchIfEmpty(Mono.error(new UserDoesNotExistException(
                                    "User not found in pending invitations."
                            )))
                            .flatMap(invitation -> {
                                // Users in AWAITING_VERIFICATION should use Reissue Invite instead
                                if(invitation.getCurrentStage().toGroupContext() == GroupContext.REISSUE) {
                                    return Mono.error(new UserNotReadyException(
                                            "User hasn't verified email yet. Use 'Reissue Invite' to send a new invitation."
                                    ));
                                }

                                // Proceed with Keycloak update
                                return Mono.fromCallable(() -> adminManager.findUserByUserId(userId)
                                                .orElseThrow(UserDoesNotExistException::new))
                                        .subscribeOn(Schedulers.boundedElastic())
                                        .flatMap(userRep -> {
                                                    GroupChange groupChange = request.groupChange();
                                                    EnabledChange enabledChange = request.enabledChange();
                                                    GroupContext context = GroupContext.PENDING;

                                                    GroupPath targetGroup = groupChange != null ? groupChange.group() : null;

                                                    return validatePendingInviteGroupTransition(userId, targetGroup, viewerContext, GroupContext.PENDING)
                                                            .flatMap(currentGroups -> {
                                                                        validateAuditReasons(context, currentGroups, groupChange, enabledChange);
                                                                        return applyUserUpdatesInKeycloak(userId, context, groupChange, enabledChange, userRep, currentGroups, viewerContext);
                                                                    }
                                                            );
                                                }
                                        );
                            })
                            .flatMap(keycloakUserDto -> adminInvitationService.updateInvitation(keycloakUserDto, viewerContext))
                            .flatMap(pendingAdminInviteResponse ->
                                    getGroupsAndActions(GroupContext.PENDING, pendingAdminInviteResponse.getUserId().toString(), viewerContext)
                                            .flatMap(groupsAndActions -> {
                                                return userAuditService.getRecentUserHistory(pendingAdminInviteResponse.getUserId(), viewerContext)
                                                        .collectList()
                                                        .map(history ->
                                                                new OperationResponse<>(
                                                                        pendingAdminInviteResponse,
                                                                        groupsAndActions,
                                                                        GroupContext.PENDING.toDetail(),
                                                                        "Pending user updated. Continue managing their pending status.",
                                                                        history
                                                                )
                                                        );
                                                }
                                            )

                            );
                });
    }

    /**
     * Updates a user as an admin.
     * Used for fully onboarded users who are already synced to app_users.
     */
    @Override
    public Mono<OperationResponse<UserResponse>> updateUserAsAdmin(String userId, AdminUpdateUserRequest request, ViewerContext viewerContext) {
        UUID userUUID = UUID.fromString(userId);

        return appUserRepository.existsByKeycloakId(userUUID)
                .flatMap(inAppUsers -> {
                    // If not in app_users, check if they're in the lobby
                    if (!inAppUsers) {
                        return buildPendingUserError(userUUID);
                    }

                    // Proceed with Keycloak update
                    return Mono.fromCallable(() -> adminManager.findUserByUserId(userId)
                                    .orElseThrow(UserDoesNotExistException::new))
                            .subscribeOn(Schedulers.boundedElastic())
                            .flatMap(userRep -> {
                                        GroupChange groupChange = request.groupChange();
                                        EnabledChange enabledChange = request.enabledChange();
                                        GroupContext context = GroupContext.SYNCED;

                                        GroupPath targetGroup = groupChange != null ? groupChange.group() : null;
                                        Boolean targetEnabled = enabledChange != null ? enabledChange.isEnabled() : null;

                                        return  validateSyncedUserModification(userId, targetGroup, targetEnabled, viewerContext)
                                                .flatMap(currentGroups -> {
                                                            validateAuditReasons(context, currentGroups, groupChange, enabledChange);
                                                            return applyUserUpdatesInKeycloak(userId, context, groupChange, enabledChange, userRep, currentGroups, viewerContext);
                                                        }
                                                );
                                    }
                            )
                            .flatMap(keycloakUserDto ->
                                    appUserService.getAppUserWithContext(keycloakUserDto, viewerContext)
                                            .flatMap(userResponse ->
                                                    getGroupsAndActions(GroupContext.SYNCED, userResponse.getUserId().toString(), viewerContext)
                                                            .flatMap(groupsAndActions -> {
                                                                return  userAuditService.getRecentUserHistory(userResponse.getUserId(), viewerContext)
                                                                        .collectList()
                                                                        .map(history ->
                                                                                new OperationResponse<>(
                                                                                        userResponse,
                                                                                        groupsAndActions,
                                                                                        GroupContext.SYNCED.toDetail(),
                                                                                        "User updated. You can continue managing their profile or group assignments.",
                                                                                        history
                                                                                )
                                                                        );
                                                                }
                                                            )
                                            )
                            );
                });
    }

    @Override
    public Mono<OperationResponse<UserResponse>> administrativeCorrection(String userId, AdministrativeCorrectionRequest request, ViewerContext viewerContext) {
        UUID userUUID = UUID.fromString(userId);

        // 1. Superadmin check
        if(!viewerContext.isSuperAdmin()) {
            return Mono.error(new InsufficientPermissionException(
                    "Only superadmins can perform administrative corrections of this nature."
            ));
        }

        // 2. Acknowledgment check (speed bump)
        if(!Boolean.TRUE.equals(request.acknowledged())){
            return Mono.error(new ApiException(
                    "Administrative correction requires explicit acknowledgement.",
                    ErrorCode.VALIDATION_FAILED
            ));
        }

        // 3. Validate reason is provided (always required for corrections
        // regardless of global toggle
        if(request.reasonKey() == null){
            return Mono.error(new ApiException(
                    "A reason is required for administrative corrections",
                    ErrorCode.VALIDATION_FAILED
            ));
        }

        return appUserRepository.existsByKeycloakId(userUUID)
                .flatMap(inAppUsers -> {
                    // If not in app_users, check if they're in the lobby
                    if (!inAppUsers) {
                        return buildPendingUserError(userUUID);
                    }

                    // Proceed with Keycloak update
                    return Mono.fromCallable(() -> adminManager.findUserByUserId(userId)
                                    .orElseThrow(UserDoesNotExistException::new))
                            .subscribeOn(Schedulers.boundedElastic())
                            .flatMap(userRep -> {
                                        GroupChange groupChange = new GroupChange(request.targetGroup(), request.reasonKey(), request.customReason());
                                        GroupContext context = GroupContext.SYNCED;

                                        GroupPath targetGroup = groupChange.group();

                                        return  validateSyncedUserAdministrativeCorrection(userId, targetGroup, viewerContext)
                                                .flatMap(currentGroups -> {

                                                        GroupPath currentGroup = GroupPath.getPrimaryGroup(currentGroups);

                                                        validateReasonMatchesAction(
                                                                groupChange.reasonKey(),
                                                                Set.of(UserAuditAction.GROUP_CHANGED),
                                                                currentGroup,
                                                                targetGroup,
                                                                context
                                                        );

                                                        return applyAdministrativeGroupChange(userId, groupChange, currentGroups, viewerContext);
                                                    }
                                                );
                                    }
                            )
                            .flatMap(keycloakUserDto ->
                                    appUserService.getAppUserWithContext(keycloakUserDto, viewerContext)
                                            .flatMap(userResponse ->
                                                    getGroupsAndActions(GroupContext.SYNCED, userResponse.getUserId().toString(), viewerContext)
                                                            .flatMap(groupsAndActions -> {
                                                                        return  userAuditService.getRecentUserHistory(userResponse.getUserId(), viewerContext)
                                                                                .collectList()
                                                                                .map(history ->
                                                                                        new OperationResponse<>(
                                                                                                userResponse,
                                                                                                groupsAndActions,
                                                                                                GroupContext.SYNCED.toDetail(),
                                                                                                "Administrative correction applied. " +
                                                                                                        "The user's group has been adjusted outside the standard hierarchy.",
                                                                                                history
                                                                                        )
                                                                                );
                                                                    }
                                                            )
                                            )
                            );
                });
    }

    /**
     * Revokes an invitation for a pending user.
     * Permanently removes the user from Keycloak and marks invitation as complete.
     */
    @Override
    public Mono<Void> revokeInvitation(String userId, RevokeInvitationRequest request, ViewerContext viewerContext) {
        UUID userUUID = UUID.fromString(userId);

        // Validate reason if required
        validateReasonProvided(
                request.reasonKey(),
                request.customReason(),
                "invitation revocation"
        );

        // Validate reason matches action if template provided
        validateReasonMatchesAction(
                request.reasonKey(),
                Set.of(UserAuditAction.INVITE_REVOKED),
                null,   // revocation has no current group
                null,   // revocation has no target group
                GroupContext.REVOKE
        );

        return appUserRepository.existsByKeycloakId(userUUID)
                .flatMap(inAppUsers ->
                        Mono.fromCallable(() -> {
                                    // Fetch latest state from Keycloak
                                    UserRepresentation userRep = adminManager.findUserByUserId(userId)
                                            .orElseThrow(UserDoesNotExistException::new);

                                    // Cannot revoke if already synced
                                    if (inAppUsers) {
                                        throw new UserAlreadyActiveException();
                                    }

                                    // Delete from Keycloak
                                    adminManager.deleteUser(userId);
                                    return userId;
                                })
                                .subscribeOn(Schedulers.boundedElastic())

                )
                .then(userAuditService.logInviteRevoked(
                                userUUID,
                                UUID.fromString(viewerContext.getUserId()),
                                request.reasonKey(),
                                request.customReason()
                        )
                .then(adminInvitationService.completeInvitation(userUUID)));

    }


    /**
     * Returns available groups for a given operation context.
     * This is the single source of truth for dropdown options.
     */
    @Override
    public Mono<List<AssignableGroup>> getAssignableGroups(GroupContext context, String userId, ViewerContext viewerContext){
        return switch (context){
            case CREATE -> getGroupsForCreate(viewerContext);
            case REISSUE -> getGroupsForReissue(userId, viewerContext);
            case PENDING -> getGroupsForPendingUpdate(userId, viewerContext);
            case SYNCED ->  getGroupsForSyncedUpdate(userId, viewerContext);
            case REVOKE -> Mono.just(List.of()); // revocation is terminal — no assignable groups
        };
    }

    @Override
    public Mono<AdminUserDetailsDto<UserResponse>> getAdminUserDetails(String userId, ViewerContext viewerContext) {

        UUID userUUID = UUID.fromString(userId);
        return Mono.fromCallable(() ->
                        // Blocking lookup, then map to Response DTO
                        adminManager.findUserByUserId(userId)
                                .orElseThrow(UserDoesNotExistException::new)
                )
                .subscribeOn(Schedulers.boundedElastic())
                .flatMap(userRep -> {
                    // Get current group
                    String currentGroupPath = adminManager.getUserPrimaryGroupPath(userRep.getId());
                    GroupPath currentGroup = GroupPath.fromPath(currentGroupPath);

                    return appUserService.getAppUserWithContext(keycloakUserDtoMapper.mapToKeycloakUserDto(userRep), viewerContext)
                            .flatMap(userResponse ->
                                 getGroupsAndActions(GroupContext.SYNCED, userId, viewerContext)
                                        .flatMap(groupsAndActions -> {
                                            return  userAuditService.getRecentUserHistory(userUUID, viewerContext)
                                                    .collectList()
                                                    .map(history ->
                                                            new AdminUserDetailsDto<>(
                                                                    UserType.SYNCED,
                                                                    userResponse,
                                                                    currentGroup,
                                                                    groupsAndActions,
                                                                    history,
                                                                    "This is the user's full profile. Use the available groups to manage their permissions."
                                                            )
                                                    );
                                            }
                                        )
                            );

                });

    }

    @Override
    public Mono<AdminUserDetailsDto<PendingAdminInviteResponse>> getPendingInviteDetails(String userId, ViewerContext viewerContext) {
        UUID userUUID = UUID.fromString(userId);
        return appUserRepository.existsByKeycloakId(userUUID)
                .flatMap(inAppUsers -> {
                    if(inAppUsers){
                        return Mono.error(new ApiException(
                                "User is already synced: Use 'Get Synced User Details' instead",
                                ErrorCode.VALIDATION_FAILED
                        ));
                    }

                    return  adminInvitationService.getPendingInvite(userId, viewerContext)
                            .flatMap(pendingAdminInviteResponse -> {
                                String currentGroupPath = adminManager.getUserPrimaryGroupPath(userId);

                                GroupPath currentGroup = GroupPath.fromPath(currentGroupPath);

                                // Choose the context based on the onboarding stage
                                GroupContext context = pendingAdminInviteResponse.getCurrentStageEnum().toGroupContext();

                                return getGroupsAndActions(context, userId, viewerContext)
                                            .flatMap(groupsAndActions -> {
                                                return  userAuditService.getUserHistoryList(userUUID, viewerContext)
                                                        .collectList()
                                                        .map(history ->
                                                                new AdminUserDetailsDto<>(
                                                                        UserType.PENDING,
                                                                        pendingAdminInviteResponse,
                                                                        currentGroup,
                                                                        groupsAndActions,
                                                                        history,
                                                                        "This is the pending user's full. Use the available groups to manage their permissions."
                                                                )
                                                        );
                                                }
                                            );

                            });
                });
    }


    /**
     * Groups available for CREATE USER operation.
     * Rule 5.1: Only MEMBERS_NEW or MODERATORS_PROFESSIONAL
     * Rule 7.1: MODERATORS_PROFESSIONAL requires superadmin
     */
    private Mono<List<AssignableGroup>> getGroupsForCreate(ViewerContext viewerContext) {

        List<AssignableGroup> result = new ArrayList<>();

        // 1. MEMBERS_NEW - always available
        result.add(new AssignableGroup(
                GroupPath.MEMBERS_NEW,
                false,
                ActionType.SAME,
                null,
                List.of(),
                null
        ));

        // 2. MODERATORS_PROFESSIONAL - only if superadmin. Rule 7.1
        if(viewerContext.isSuperAdmin()){
            result.add(new AssignableGroup(
                    GroupPath.MODERATORS_PROFESSIONAL,
                    false,
                    ActionType.SAME,
                    null,
                    List.of(),
                    null
            ));
        }

        // Sort by hierarchy level (highest first)
        result.sort((a, b) -> Integer.compare(
                GroupPath.getHierarchyLevel(GroupPath.fromPath(b.group().getPath())),
                GroupPath.getHierarchyLevel(GroupPath.fromPath(a.group().getPath()))
        ));

        return Mono.just(result);

    }


    /**
     * Groups available for REISSUE INVITATION operation
     * Same as reissue - pending users can only be assigned pending groups.
     */
    private Mono<List<AssignableGroup>> getGroupsForReissue(String userId, ViewerContext viewerContext) {
        return getGroupsForPendingOperation(userId, GroupContext.REISSUE, viewerContext);

    }

    /**
     * Groups available for UPDATE PENDING INVITE operation.
     * Same as reissue - pending users can only be assigned pending groups.
     */
    private Mono<List<AssignableGroup>> getGroupsForPendingUpdate(String userId, ViewerContext viewerContext) {
        return getGroupsForPendingOperation(userId, GroupContext.PENDING, viewerContext);
    }


    /**
     * Groups available for REISSUE INVITATION/ UPDATE PENDING INVITE operation.
     * Rule 5.2: Can freely move between MEMBERS_NEW and MODERATORS_PROFESSIONAL
     * Rule 5.3: No admin tiers
     * Rule 7.1: MODERATORS_PROFESSIONAL requires superadmin
     */
    private Mono<List<AssignableGroup>> getGroupsForPendingOperation(String userId, GroupContext context, ViewerContext viewerContext) {
        if(userId == null){
            throw new ApiException(
                    String.format("UserId required for %s context", context.getDisplayName()),
                    ErrorCode.VALIDATION_FAILED
            );
        }

        return Mono.fromCallable(()-> {

            UserRepresentation userRep = adminManager.findUserByUserId(userId)
                    .orElseThrow(UserDoesNotExistException::new);

            String currentGroupPath = adminManager.getUserPrimaryGroupPath(userRep.getId());
            GroupPath currentGroup = GroupPath.fromPath(currentGroupPath);

            List<AssignableGroup> result = new ArrayList<>();

            // Determine expected audit action based on context
            UserAuditAction expectedAuditActionEnum = context == GroupContext.REISSUE
                    ? UserAuditAction.INVITE_REISSUED
                    : UserAuditAction.GROUP_CHANGED;

            // Helper to instantly pre-filter valid reasons for a target group in memory
            Function<GroupPath, List<UserAuditReasonDefinitionDto>> getMatchingReasons =
                    (targetGroup) -> UserAuditReasonKey.getValidReasons(Set.of(expectedAuditActionEnum), currentGroup, targetGroup, context);

            // Correction flow: If currently in an invalid group, allow correction
            boolean needsCorrection = currentGroup != null && (currentGroup != GroupPath.MEMBERS_NEW &&
                    currentGroup != GroupPath.MODERATORS_PROFESSIONAL);

            // 1. If user is in admin tier, show it as CORRECT with warning
            if(needsCorrection){
                log.warn("User {} is in '{}' but is pending. Correction available.",
                        userId, currentGroup.getDisplayName());

                result.add(new AssignableGroup(
                        currentGroup,
                        true,
                        ActionType.CORRECT,
                        Set.of(expectedAuditActionEnum),
                        List.of(),  // no valid reasons — this entry is a warning, not an assignment option
                        "⚠️ User is pending but assigned to '" + currentGroup.getDisplayName() +
                                "'. Please correct to " +
                                (viewerContext.isSuperAdmin()? "'New members' or 'Professional moderators'." : "'New members'.")
                ));
            }

            // 2. MEMBERS_NEW - always available
            result.add(new AssignableGroup(
                    GroupPath.MEMBERS_NEW,
                    GroupPath.MEMBERS_NEW == currentGroup,
                    ActionType.SAME,
                    Set.of(expectedAuditActionEnum),
                    getMatchingReasons.apply(GroupPath.MEMBERS_NEW),
                    null
            ));

            // 3. MODERATORS_PROFESSIONAL - only if superadmin. Rule 7.1
            if(viewerContext.isSuperAdmin()){
                result.add(new AssignableGroup(
                        GroupPath.MODERATORS_PROFESSIONAL,
                        GroupPath.MODERATORS_PROFESSIONAL == currentGroup,
                        ActionType.SAME,
                        Set.of(expectedAuditActionEnum),
                        getMatchingReasons.apply(GroupPath.MODERATORS_PROFESSIONAL),
                        null
                ));
            }

            // Sort by hierarchy level (highest first)
            result.sort((a, b) -> Integer.compare(
                    GroupPath.getHierarchyLevel(GroupPath.fromPath(b.group().getPath())),
                    GroupPath.getHierarchyLevel(GroupPath.fromPath(a.group().getPath()))
            ));

            return result;

        }).subscribeOn(Schedulers.boundedElastic());

    }



    /**
     * Groups available for UPDATE SYNCED USER operation.
     * Rule 1.1, 1.2, 1.3: Full hierarchy based on current user's group
     * Rule 7.2: Regular admins can promote to MODERATORS_PROFESSIONAL
     * Rule 7.3: Only superadmins can assign admin tiers
     * This method builds two blocks:
     *      1. Standard block: hierarchy-reachable groups (existing logic).
     *      2. Correction block: superadmin-only, non-standard-reachable groups
     *          (appended after, no overlap). See § 7a in ADMIN_AUDIT_ARCHITECTURE.md.
     */
    private Mono<List<AssignableGroup>> getGroupsForSyncedUpdate(String userId, ViewerContext viewerContext){
        if(userId == null){
            throw new ApiException(
                    String.format("UserId required for %s context", GroupContext.SYNCED),
                    ErrorCode.VALIDATION_FAILED
            );
        }

        return Mono.fromCallable(()->{

            // Get current user's group (blocking call)
            UserRepresentation userRep = adminManager.findUserByUserId(userId)
                    .orElseThrow(UserDoesNotExistException::new);

            String currentGroupPath = adminManager.getUserPrimaryGroupPath(userRep.getId());
            GroupPath currentGroup = GroupPath.fromPath(currentGroupPath);
            GroupPath viewerGroup = GroupPath.getPrimaryGroup(viewerContext.getGroups());

            boolean isSelfModification = isSelfModification(userId, viewerContext);

            // ─── Standard block: hierarchy-reachable groups ───
            List<GroupPath> reachableGroups = new ArrayList<>();

            // Add all other groups from hierarchy (excluding admin tiers if not superadmin)
            for(GroupPath group : GroupPath.getHierarchy()){

                // 1. Skip ADMINISTRATORS and SUPER_ADMINISTRATORS if not superadmin (Rule 7.3)
                // But allow the current group (for self-modification)
                if ((group == GroupPath.ADMINISTRATORS || group == GroupPath.SUPER_ADMINISTRATORS)
                        && !viewerContext.isSuperAdmin() && !(isSelfModification && group == currentGroup)) {
                    continue;
                }

                // 2. Same-level protection (Rule 3.1, 3.2) - Skip if self-modification
                if(!isSelfModification){
                    // Superadmin cannot modify other superadmin
                    if(currentGroup == GroupPath.SUPER_ADMINISTRATORS && viewerGroup == GroupPath.SUPER_ADMINISTRATORS){
                        continue;
                    }

                    // Admin cannot modify other admin
                    if(currentGroup == GroupPath.ADMINISTRATORS && viewerGroup == GroupPath.ADMINISTRATORS){
                        continue;
                    }

                }

                // 3. Self-modification: block self-promotion (Rule 2.1, 2.2)
                if(isSelfModification){
                    // Self-promotion is blocked (can't move to higher level
                    if(GroupPath.isPromotion(currentGroup, group)){
                        continue;
                    }

                    // Self-demotion is allowed (shown in dropdown)
                }

                // 4. Only show groups that are reachable (one step up/down or via Rule 1.3)
                if(group == currentGroup || GroupPath.isValidTransition(currentGroup, group)){
                    // 5. Rule 1.3: Professional Exception - Direct to MODERATORS_PROFESSIONAL from ANY LOWER tier

                    // Block demotion to MODERATORS_PROFESSIONAL from higher tiers
                    if(group == GroupPath.MODERATORS_PROFESSIONAL && GroupPath.isDemotion(currentGroup, group)){
                        continue; // Skip demotion to MODERATORS_PROFESSIONAL
                    }
                    reachableGroups.add(group);
                }


            }

            List<AssignableGroup> result = reachableGroups.stream()
                    .distinct()
                    // Reverse order : highest level first (promotion at the top)
                    .sorted((a, b) -> Integer.compare(
                            GroupPath.getHierarchyLevel(b),
                            GroupPath.getHierarchyLevel(a)
                    ))
                    .map(group -> {
                        // Determine action type
                        ActionType action = null;
                        Set<UserAuditAction> expectedAuditActionEnums = Set.of();

                        GroupContext context = GroupContext.SYNCED;

                        if(group == currentGroup) {
                            action = ActionType.SAME;
                            // No reason needed
                        }

                        else if(GroupPath.isPromotion(currentGroup, group)) {
                            action = ActionType.PROMOTE;
                            expectedAuditActionEnums = UserAuditAction.forGroupChange(context, currentGroup, group);
                        }

                        else if(GroupPath.isDemotion(currentGroup, group)) {
                            action = ActionType.DEMOTE;
                            expectedAuditActionEnums = UserAuditAction.forGroupChange(context, currentGroup, group);
                        }

                        // Pre-filter audit reasons that match this specific action type AND group constraint
                        List<UserAuditReasonDefinitionDto> matchingReasons = List.of();
                        if(!expectedAuditActionEnums.isEmpty()){
                            matchingReasons = UserAuditReasonKey.getValidReasons(expectedAuditActionEnums, currentGroup, group, context);
                        }

                        return new AssignableGroup(
                                group,
                                group.equals(currentGroup),
                                action,
                                expectedAuditActionEnums, // set → constructor converts to List<EnumDetailResponse>
                                matchingReasons,
                                null
                        );
                    })
                    .collect(Collectors.toCollection(ArrayList::new));

            // ─── Correction block: superadmin-only, no-overlap ───
            // Only when the viewer can actually modify the target user. Peer protection (Rule 3.1, 3.2) and
            // Self-modification restrictions (Rule 2.1, 2.2) are enforced at validation time;
            // The dropdown must not present options that would be rejected
            if(viewerContext.isSuperAdmin()
                    && !isSelfModification
                    && !(currentGroup == GroupPath.SUPER_ADMINISTRATORS && viewerGroup == GroupPath.SUPER_ADMINISTRATORS)
                    && !(currentGroup == GroupPath.ADMINISTRATORS && viewerGroup == GroupPath.ADMINISTRATORS)
            ){
                int currentLevel = GroupPath.getHierarchyLevel(currentGroup);
                Set<GroupPath> reachableSet = new HashSet<>(reachableGroups);

                List<GroupPath> correctionTargets = new ArrayList<>();
                for(GroupPath group : GroupPath.getHierarchy()){
                    // Must strictly be below current group
                    if(GroupPath.getHierarchyLevel(group) >= currentLevel) continue;

                    // Must not be an admin tier
                    if(group == GroupPath.ADMINISTRATORS || group == GroupPath.SUPER_ADMINISTRATORS) continue;

                    // Must not be in the standard block (no overlap)
                    if(reachableSet.contains(group)) continue;

                    correctionTargets.add(group);


                 }

                //  Sort correction targets by hierarchy level (highest first, matching standard block)
                correctionTargets.sort((a, b) -> Integer.compare(
                        GroupPath.getHierarchyLevel(b),
                        GroupPath.getHierarchyLevel(a)
                ));

                for(GroupPath group : correctionTargets) {
                    Set<UserAuditAction> correctionActions = Set.of(UserAuditAction.GROUP_CHANGED);

                    List<UserAuditReasonDefinitionDto> correctionReasons =
                            UserAuditReasonKey.getValidReasons(
                                    correctionActions, currentGroup, group, GroupContext.SYNCED
                            );

                    result.add(new AssignableGroup(
                            group,
                            false,
                            ActionType.CORRECT,
                            correctionActions,
                            correctionReasons,
                            "Administrative correction — bypasses hierarchy rules. Superadmin only."
                    ));
                }

            }

            return result;

        }).subscribeOn(Schedulers.boundedElastic());

    }

    /**
     * Returns the non-group actions available for a given user in a given context.
     * Counterpart to {@link #getAssignableGroups(GroupContext, String, ViewerContext)}.
     * <p>Administrative correction  is a separate endpoint and does not appear
     * in this list.
     */
    @Override
    public Mono<List<AvailableAction>> getAvailableActions(GroupContext context, String userId, ViewerContext viewerContext
    ) {
        return switch (context) {
            case CREATE -> Mono.just(List.of());  // user doesn't exist yet
            case REISSUE -> getActionsForReissue(userId);
            case PENDING -> getActionsForPending(userId);
            case SYNCED -> getActionsForSynced(userId, viewerContext);
            case REVOKE -> Mono.just(List.of());   // revocation is terminal
        };
    }

    /**
     * Non-group actions available after a reissue.
     *
     * <p>The operation just performed was {@code reissueAdminInvitation}. What
     * can the admin do next? Revoke — if the invitation hasn't been verified.
     * Enable/disable is NOT available during reissue (the request DTO does not
     * accept {@code EnabledChange}).
     */
    private Mono<List<AvailableAction>> getActionsForReissue(String userId) {
        if(userId == null){
            throw new ApiException(
                    String.format("UserId required for %s context", GroupContext.REISSUE.getDisplayName()),
                    ErrorCode.VALIDATION_FAILED
            );
        }

        return Mono.fromCallable(() -> {
            // Revoke is available for any pending user (the caller guarantees the
            // user exists and is not synced — see reissueAdminInvitation). Reissue's
            // isEmailVerified restriction does not apply to revoke:
            // verified-but-pending users can still be revoked (Rule 5.5)
            return List.of(new AvailableAction(
                    UserAuditAction.INVITE_REVOKED.toDetail(),
                    UserAuditReasonKey.getValidReasons(
                            Set.of(UserAuditAction.INVITE_REVOKED), null, null, GroupContext.REVOKE
                    )
            ));
        }).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * Non-group actions available for a pending user.
     *
     * <p>Only revocation appears here — reissue is surfaced via
     * {@link AssignableGroup} (its reasons appear under the {@code INVITE_REISSUED}
     * action type there). Revocation is a distinct operation with its own endpoint,
     * so its reasons need to be surfaced here.
     */
    private Mono<List<AvailableAction>> getActionsForPending(String userId) {
        if(userId == null){
            throw new ApiException(
                    String.format("UserId required for %s context", GroupContext.PENDING.getDisplayName()),
                    ErrorCode.VALIDATION_FAILED
            );
        }

        return Mono.fromCallable(()-> {
            UserRepresentation userRep = adminManager.findUserByUserId(userId)
                    .orElseThrow(UserDoesNotExistException::new);

            // Enable/disable toggle — no self-check here (pending users cannot be
            // the viewer, so self-modification is inapplicable).
            boolean isEnabled = Boolean.TRUE.equals(userRep.isEnabled());

            List<AvailableAction> result = new ArrayList<>();

            if (!isEnabled) {
                result.add(new AvailableAction(
                        UserAuditAction.ENABLED.toDetail(),
                        UserAuditReasonKey.getValidReasons(Set.of(UserAuditAction.ENABLED), null, null, GroupContext.PENDING)
                ));
            } else {
                // Enabled — offer DISABLED (no self-check: pending users cannot be the viewer)
                result.add(new AvailableAction(
                        UserAuditAction.DISABLED.toDetail(),
                        UserAuditReasonKey.getValidReasons(Set.of(UserAuditAction.DISABLED), null, null, GroupContext.PENDING)
                ));
            }

            // Revoke — always available for pending users (Rule 5.5: verification
            // status does not affect revocability).
            result.add(new AvailableAction(
                    UserAuditAction.INVITE_REVOKED.toDetail(),
                    UserAuditReasonKey.getValidReasons(
                            Set.of(UserAuditAction.INVITE_REVOKED), null, null, GroupContext.REVOKE
                    )
            ));

            return result;
        }).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * Non-group actions available for a synced user: enable or disable toggle.
     *
     * <p>Only the currently-applicable action is included:
     * <ul>
     *   <li>If the user is enabled → {@code DISABLED} (to disable them), unless
     *       the viewer is the user themselves (self-disable blocked).</li>
     *   <li>If the user is disabled → {@code ENABLED} (to enable them).</li>
     * </ul>
     *
     * <p><b>Note:</b> the last-superadmin safeguard ({@code validateLastUserSafeguard})
     * is NOT checked preemptively here. It requires an async count, and it's a
     * validation-time concern — attempting to disable the last superadmin throws
     * a clear {@code SystemIntegrityException} at mutation time. Mirroring the
     * self-disable check (a simple boolean) is done here because it mirrors the
     * preemptive filtering pattern already used in {@code getGroupsForSyncedUpdate}.
     */
    private Mono<List<AvailableAction>> getActionsForSynced(String userId, ViewerContext viewerContext) {
        if(userId == null){
            throw new ApiException(
                    String.format("UserId required for %s context", GroupContext.SYNCED.getDisplayName()),
                    ErrorCode.VALIDATION_FAILED
            );
        }

        return Mono.fromCallable(()-> {
            UserRepresentation userRep = adminManager.findUserByUserId(userId)
                    .orElseThrow(UserDoesNotExistException::new);

            String currentGroupPath = adminManager.getUserPrimaryGroupPath(userRep.getId());
            GroupPath currentGroup = GroupPath.fromPath(currentGroupPath);
            GroupPath viewerGroup = GroupPath.getPrimaryGroup(viewerContext.getGroups());

            boolean isEnabled = Boolean.TRUE.equals(userRep.isEnabled());
            boolean isSelfModification = isSelfModification(userId, viewerContext);


            List<AvailableAction> result = new ArrayList<>();

            // Enable — available if currently disabled
            if(!isEnabled){
                result.add(new AvailableAction(
                        UserAuditAction.ENABLED.toDetail(),
                        UserAuditReasonKey.getValidReasons(Set.of(UserAuditAction.ENABLED), null, null, GroupContext.SYNCED)
                ));
            }
            else if(!isSelfModification){
                // Only offer disable if not self. Last-superadmin check is deferred
                // to validation (validateLastUserSafeguard) because it requires an
                // async count.

                // Superadmin cannot disable other superadmin
                if(currentGroup == GroupPath.SUPER_ADMINISTRATORS && viewerGroup == GroupPath.SUPER_ADMINISTRATORS){
                    return result;
                }

                // Admin cannot disable other admin
                if(currentGroup == GroupPath.ADMINISTRATORS && viewerGroup == GroupPath.ADMINISTRATORS){
                    return result;
                }

                result.add(new AvailableAction(
                        UserAuditAction.DISABLED.toDetail(),
                        UserAuditReasonKey.getValidReasons(Set.of(UserAuditAction.DISABLED), null, null, GroupContext.SYNCED)
                ));
            }

            // Enabled and self — no action available (self-disable blocked)
            return result;
        }).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * Builds a {@link GroupsAndActions} wrapper by fetching both dimensions
     * in parallel and combining them. Used by all mutation responses and
     * detail responses.
     */
    private Mono<GroupsAndActions> getGroupsAndActions(GroupContext context, String userId, ViewerContext viewerContext){
        return Mono.zip(
                getAssignableGroups(context, userId, viewerContext),
                getAvailableActions(context, userId, viewerContext)
        ).map(tuple -> new GroupsAndActions(tuple.getT1(), tuple.getT2()));
    }

    // ==================== PRIVATE HELPERS ====================

    /**
     * Handles the invitation flow for a newly created or reissued user.
     * Creates a verification link and optionally triggers a Novu email.
     */
    private Mono<AdminCreateUserResponse> handleInvitationFlow(AdminUserContext ctx) {
        return verificationService.createVerificationLink(ctx.email, VerificationType.INVITED, ctx.newGroupPath, null)
                .flatMap(invitationLink -> {
                    // Only send email if the admin requested it
                    if (ctx.sendInvitationEmail) {
                        AdminInvitePayload payload = new AdminInvitePayload(
                                ctx.firstName,
                                ctx.tempPassword,
                                invitationLink,
                                ctx.newGroupPath
                        );

                        return novuService.triggerEvent(NovuWorkflow.ADMIN_ONBOARDING_INVITE, ctx.userId, ctx.email, payload)
                                .map(sentStatus -> new AdminCreateUserResponse(
                                        ctx.userId,
                                        ctx.username,
                                        ctx.tempPassword,
                                        invitationLink,
                                        sentStatus
                                ));
                    }

                    return Mono.just(new AdminCreateUserResponse(
                            ctx.userId,
                            ctx.username,
                            ctx.tempPassword,
                            invitationLink,
                            false
                    ));
                });
    }

    /**
     * Generates a username from first and last names.
     * Normalizes Unicode characters and removes invalid characters.
     * Falls back to manual username requirement if generation fails.
     */
    private String generateUsername(String firstName, String lastName) {
        // Normalize Unicode characters (é → e, ç → c)
        String normalizedFirstName = normalizeUnicode(firstName.toLowerCase());
        String normalizedLastName = normalizeUnicode(lastName.toLowerCase());

        String base = "%s.%s".formatted(normalizedFirstName, normalizedLastName);

        // Remove invalid characters (only allow letters, numbers, dots, underscores)
        String cleaned = base.replaceAll("[^a-z0-9._]", "");
        // Remove leading/trailing dots and underscores
        cleaned = cleaned.replaceAll("^[._]+|[._]+$", "");
        // Replace multiple consecutive dots/underscores with single
        cleaned = cleaned.replaceAll("[._]{2,}", ".");

        // Validate generated username
        if (cleaned.isEmpty()) {
            throw new UsernameGenerationException(
                    String.format(
                            "Could not generate a valid username from names: '%s %s'. " +
                                    "Please provide a username manually.",
                            firstName, lastName
                    )
            );
        } else if (cleaned.length() < 3) {
            throw new UsernameGenerationException(
                    String.format(
                            "Could not generate username '%s' is too short (minimum 3 characters). " +
                                    "Please provide a username manually.",
                            cleaned
                    )
            );
        }

        // Truncate to maximum length
        return cleaned.substring(0, Math.min(cleaned.length(), 30));
    }

    /**
     * Generates a secure temporary password with at least one of each character type.
     * Uses character sets that avoid ambiguous characters (no 0, O, I, l, 1, etc.).
     */
    private String generateTemporaryPassword() {
        final int PASSWORD_LENGTH = 12;

        // Character sets that avoid ambiguous characters
        String upper = "ABCDEFGHJKLMNPQRSTUVWXYZ"; // No I, O
        String lower = "abcdefghijkmnopqrstuvwxyz"; // No l
        String digits = "23456789"; // No 0, 1
        String special = "!@#$%^&*";

        SecureRandom random = new SecureRandom();

        // Build password ensuring at least one of each required type
        StringBuilder password = new StringBuilder();
        password.append(upper.charAt(random.nextInt(upper.length())));
        password.append(lower.charAt(random.nextInt(lower.length())));
        password.append(digits.charAt(random.nextInt(digits.length())));
        password.append(special.charAt(random.nextInt(special.length())));

        // Fill the rest with random characters
        String allChars = upper + lower + digits + special;
        for (int i = 4; i < PASSWORD_LENGTH; i++) {
            password.append(allChars.charAt(random.nextInt(allChars.length())));
        }

        // Shuffle to randomize positions
        char[] chars = password.toString().toCharArray();
        for (int i = chars.length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            char temp = chars[i];
            chars[i] = chars[j];
            chars[j] = temp;
        }

        return new String(chars);
    }

    /**
     * Determines required actions for a user based on their group.
     * Currently, all admin-created users must verify their email.
     */
    private List<String> determineRequiredActions(GroupPath group) {
        List<RequiredAction> actions = new ArrayList<>();
        actions.add(RequiredAction.VERIFY_EMAIL);
        return actions.stream().map(Enum::name).toList();
    }

    /**
     * Builds a stage-aware "user not ready" error for a pending user.
     *
     * <p>Used by endpoints that require a synced user but might be called for a
     * pending user. The error message names the correct endpoint based on the
     * user's onboarding stage:
     * <ul>
     *   <li>{@code AWAITING_VERIFICATION} (REISSUE context) → "Use 'Reissue Invite'"</li>
     *   <li>{@code AWAITING_PASSWORD_RESET} / {@code AWAITING_PROFILE_COMPLETION}
     *       (PENDING context) → "Use 'Update Pending Invite'"</li>
     * </ul>
     *
     * <p>Returns a {@code UserDoesNotExistException} if the user is not in the
     * lobby either (completely unknown user).
     */
    private <T> Mono<OperationResponse<T>> buildPendingUserError(UUID userUUID){
        return adminInvitationRepository.findByKeycloakId(userUUID)
                .flatMap(invitation -> {
                    OnboardingStage stage = invitation.getCurrentStage();
                    GroupContext context = stage.toGroupContext();
                    String message = switch (context) {
                        case REISSUE -> "Cannot modify profile: User has not verified their email yet. " +
                                "Use 'Reissue Invite' to send a fresh invitation.";

                        case PENDING -> "Cannot modify profile: User is still in onboarding. " +
                                "Use 'Update Pending Invite' to manage their pending status.";

                        default -> throw new IllegalStateException(
                                "Unexpected GroupContext '" + context + "' for onboarding stage " + stage);
                    };
                    return Mono.<OperationResponse<T>>error(new UserNotReadyException(message));
                })
                .switchIfEmpty(Mono.error(new UserDoesNotExistException(
                        "User not found in the local system. Please ensure they've logged in at least once")));
    }

    // ============================================================
    // PENDING USER OPERATIONS
    // ============================================================

    /**
     * Validates that a group is allowed for pending users
     *
     * <p><b>Rules Applied:</b> Rules 5.3, 5.4
     * <p>Allowed: MEMBERS_NEW, MODERATORS_PROFESSIONAL
     * <p>Blocked: ADMINISTRATORS, SUPER_ADMINISTRATORS (Rule 5.3)
     * */
    private void validateNewInviteGroup(GroupPath targetGroup, ViewerContext viewerContext) {
        // Rule 5.3: Block administrative users
        if(targetGroup == GroupPath.ADMINISTRATORS || targetGroup == GroupPath.SUPER_ADMINISTRATORS){
            throw new InsufficientPermissionException(
                    String.format(
                            "Pending users cannot be assigned administrative tier '%s'. Only '%s' or '%s' are allowed",
                                targetGroup.getDisplayName(),
                                GroupPath.MEMBERS_NEW.getDisplayName(),
                                GroupPath.MODERATORS_PROFESSIONAL.getDisplayName()
                            )
            );
        }

        // Rule 5.1/5.2/5.4: Only MEMBERS_NEW or MODERATORS_PROFESSIONAL allowed for pending
        if(targetGroup != GroupPath.MEMBERS_NEW && targetGroup != GroupPath.MODERATORS_PROFESSIONAL){
            throw new InsufficientPermissionException(
                    String.format("Pending users can only be assigned to '%s' or '%s'. Received: '%s'",
                            GroupPath.MEMBERS_NEW.getDisplayName(),
                            GroupPath.MODERATORS_PROFESSIONAL.getDisplayName(),
                            targetGroup.getDisplayName())
            );
        }

        // Check superAdmin permission for MODERATOR_PROFESSIONAL
        if(targetGroup == GroupPath.MODERATORS_PROFESSIONAL && !viewerContext.isSuperAdmin()){
            throw new InsufficientPermissionException(
                    String.format("Only superadmins can assign '%s' group.",
                            GroupPath.MODERATORS_PROFESSIONAL.getDisplayName())
            );
        }

    }

    /**
     * Validates a pending invite group transition
     *
     * <p><b>Rules Applied:</b> Rules 5.2, 5.3, 5.4, 7.1
     * <p>Free movement between MEMBERS_NEW and MODERATORS_PROFESSIONAL.
     * <p>Correction: Can correct from admin tiers back to allowed groups.
     * <p>Blocked: Cannot assign admin tiers.
     * */
    private Mono<List<String>> validatePendingInviteGroupTransition(
            String targetUserId,
            GroupPath targetGroup,
            ViewerContext viewerContext,
            GroupContext operationContext // "REISSUE" or "UPDATE_PENDING"
    ) {
        return Mono.fromCallable(() -> {
                    // Get target user's current groups
                    List<String> currentGroups = adminManager.getUserGroups(targetUserId);
                    GroupPath currentGroup = GroupPath.getPrimaryGroup(currentGroups);

                     String errorPrefix = operationContext == GroupContext.REISSUE ? "Reissue" : "Pending Users";

                    if(targetGroup != null){

                        // Rule 5.3: Block administrative users
                        if(targetGroup == GroupPath.ADMINISTRATORS || targetGroup == GroupPath.SUPER_ADMINISTRATORS){
                            throw new InsufficientPermissionException(
                                    String.format(
                                            "%s invite cannot assign administrative tier '%s'. Only '%s' or '%s' are allowed",
                                            errorPrefix,
                                            targetGroup.getDisplayName(),
                                            GroupPath.MEMBERS_NEW.getDisplayName(),
                                            GroupPath.MODERATORS_PROFESSIONAL.getDisplayName()
                                    )
                            );
                        }

                        // Rules 5.2, 5.4: Allow free movement between MEMBERS_NEW and MODERATORS_PROFESSIONAL
                        if(targetGroup != GroupPath.MEMBERS_NEW && targetGroup != GroupPath.MODERATORS_PROFESSIONAL){
                            throw new InsufficientPermissionException(
                                    String.format("%s can only be assigned to '%s' or '%s'. Received: '%s'",
                                            errorPrefix,
                                            GroupPath.MEMBERS_NEW.getDisplayName(),
                                            GroupPath.MODERATORS_PROFESSIONAL.getDisplayName(),
                                            targetGroup.getDisplayName())
                            );
                        }

                        // Check superAdmin permission for MODERATOR_PROFESSIONAL
                        if(targetGroup == GroupPath.MODERATORS_PROFESSIONAL && !viewerContext.isSuperAdmin()){
                            throw new InsufficientPermissionException(
                                    String.format("Only superadmins can assign '%s' group.",
                                            GroupPath.MODERATORS_PROFESSIONAL.getDisplayName())
                            );
                        }

                        // Correction scenario: If current group is an admin tier, allow correction
                        if(currentGroup == GroupPath.ADMINISTRATORS || currentGroup == GroupPath.SUPER_ADMINISTRATORS){
                            log.warn("Correcting improperly assigned administrative tier: '{}' to pending group '{}' for user",
                                    currentGroup.getDisplayName(), targetGroup.getDisplayName());

                            // Allow the correction
                        }

                    }

                    return currentGroups;
                }).subscribeOn(Schedulers.boundedElastic());
    }

    // ============================================================
    // SYNCED USER OPERATIONS
    // ============================================================


    /**
     * Master validation for synced user modifications (standard flow).
     *
     * <p>Applies all standard synced-user validation rules in order:
     * <ol>
     *   <li>Self-modification checks (Rules 2.1, 2.2)</li>
     *   <li>Same-level protection (Rules 3.1, 3.2)</li>
     *   <li>Superadmin protection</li>
     *   <li>Hierarchy progression (Rules 1.1, 1.2, 1.3) — <b>enforced</b></li>
     *   <li>Group assignment permission (Rules 7.2, 7.3)</li>
     *   <li>Last-user safeguard (Rules 4.1, 4.2)</li>
     * </ol>
     *
     * <p><b>Sibling:</b> {@link #validateSyncedUserAdministrativeCorrection}
     * applies the same rules EXCEPT hierarchy progression — the correction
     * endpoint bypasses that one rule to allow multi-step downward moves.
     *
     * <p><b>Rules Applied:</b> 1.1, 1.2, 1.3, 2.1, 2.2, 3.1, 3.2, 4.1, 4.2, 7.2, 7.3
     */
    private Mono<List<String>> validateSyncedUserModification(
            String targetUserId,
            GroupPath targetGroup,
            Boolean isEnabled,
            ViewerContext viewerContext
    ) {
        return Mono.fromCallable(() -> {
                    // Get target user's current groups
                    List<String> currentGroups = adminManager.getUserGroups(targetUserId);
                    GroupPath currentGroup = GroupPath.getPrimaryGroup(currentGroups);
                    GroupPath viewerGroup = GroupPath.getPrimaryGroup(viewerContext.getGroups());

                    // 1. Self-modification Protection (Rules 2.1, 2.2)
                    validateSelfModification(targetUserId, currentGroup, targetGroup, isEnabled, viewerContext);

                    // 2. Same-level Protection (Rules 3.1, 3.2) — SKIP for self-modification
                    validateSameLevelProtection(targetUserId, currentGroup, viewerGroup, viewerContext);

                    // 3. Superadmin Protection
                    validateSuperAdminProtection(currentGroups,  viewerContext);

                    // 4. Hierarchy Progression (Rules 1.1, 1.2, 1.3)
                    validateHierarchyProgression(targetGroup, currentGroup);

                    // 5. Only superadmins can assign admin-level groups
                    validateGroupAssignmentPermission(targetGroup, currentGroup, viewerContext);

                    return currentGroups;
                }).subscribeOn(Schedulers.boundedElastic())
                .flatMap(currentGroups ->
                        // 5. Last-User Safeguard (Rules 4.1, 4.2)
                        validateLastUserSafeguard(targetGroup, isEnabled, currentGroups)
                );
    }

    /**
     * Master validation for synced user administrative corrections.
     *
     * <p>Applies all standard synced-user validation rules EXCEPT hierarchy
     * progression (which is the rule being bypassed):
     * <ol>
     *   <li>Self-modification checks (Rules 2.1, 2.2)</li>
     *   <li>Same-level protection (Rules 3.1, 3.2)</li>
     *   <li>Superadmin protection</li>
     *   <li><b>SKIPPED:</b> hierarchy progression (Rules 1.1, 1.2, 1.3)</li>
     *   <li>Group assignment permission (Rules 7.2, 7.3)</li>
     *   <li>Last-user safeguard (Rules 4.1, 4.2)</li>
     * </ol>
     *
     * <p>In addition to the standard rules, applies correction-specific
     * constraints via {@link #validateAdministrativeCorrectionHierarchy}:
     * target must be strictly below current, non-admin tier, and not
     * standard-reachable.
     *
     * <p><b>Sibling:</b> {@link #validateSyncedUserModification} applies the
     * same rules INCLUDING hierarchy progression.
     *
     * <p><b>Rules Applied:</b> 2.1, 2.2, 3.1, 3.2, 4.1, 4.2, 7.2, 7.3
     * (hierarchy progression 1.1, 1.2, 1.3 explicitly bypassed)
     */
    private Mono<List<String>> validateSyncedUserAdministrativeCorrection(
            String targetUserId,
            GroupPath targetGroup,
            ViewerContext viewerContext
    ) {
        // Superadmin check (defense in depth — @PreAuthorize is primary)
        if(!viewerContext.isSuperAdmin()){
            return Mono.error(new InsufficientPermissionException("Only superadmins can perform administrative corrections of this nature."));
        }

        return Mono.fromCallable(() -> {
                    // Get target user's current groups
                    List<String> currentGroups = adminManager.getUserGroups(targetUserId);
                    GroupPath currentGroup = GroupPath.getPrimaryGroup(currentGroups);
                    GroupPath viewerGroup = GroupPath.getPrimaryGroup(viewerContext.getGroups());

                    // 1. Self-modification Protection (correction variant: rejects self-correction then applies standard checks)
                    validateSelfModificationForCorrection(targetUserId, currentGroup, targetGroup, viewerContext);

                    // 2. Same-level Protection (Rules 3.1, 3.2) — SKIP for self-modification
                    validateSameLevelProtection(targetUserId, currentGroup, viewerGroup, viewerContext);

                    // 3. Superadmin Protection
                    validateSuperAdminProtection(currentGroups,  viewerContext);

                    // 4. Correction-specific constraints (replaces validateHierarchyProgression)
                    validateAdministrativeCorrectionHierarchy(targetGroup, currentGroup);

                    // 5. Only superadmins can assign admin-level groups
                    validateGroupAssignmentPermission(targetGroup, currentGroup, viewerContext);

                    return currentGroups;
                }).subscribeOn(Schedulers.boundedElastic())
                .flatMap(currentGroups ->
                        // 5. Last-User Safeguard (Rules 4.1, 4.2)
                        validateLastUserSafeguard(targetGroup, null, currentGroups)
                );
    }


    // ============================================================
    // VALIDATION METHODS (Shared)
    // ============================================================


    // Users cannot demote, promote, or disable their own accounts.
    // Superadmins and regular admins are completely blocked from self-modification.
    // Self-modification validation (Rules 2.1, 2.2).
    private void validateSelfModification(
            String targetUserId,
            GroupPath currentGroup,
            GroupPath targetGroup,
            Boolean isEnabled,
            ViewerContext viewerContext
    ) {
        if (!isSelfModification(targetUserId, viewerContext)) {
            return;
        }

        // Cannot change group at all (promotion or demotion)
        if (targetGroup != null) {

            if (GroupPath.isPromotion(currentGroup, targetGroup)) {
                throw new InsufficientPermissionException(
                        String.format("You cannot promote yourself from '%s' to '%s'. Promotions require superadmin approval.",
                                currentGroup.getDisplayName(),
                                targetGroup.getDisplayName())
                );
            }

            // Self-demotion is allowed! The last-user safeguard will prevent removing the last super-admin
            if (GroupPath.isDemotion(currentGroup, targetGroup)) {
                log.info("User {} is demoting themselves from {} to {}",
                        viewerContext.getUserId(),
                        currentGroup.getDisplayName(),
                        targetGroup.getDisplayName());
            }
        }

        // Cannot disable own account
        if (isEnabled != null  && !isEnabled) {
            throw new InsufficientPermissionException(
                    "You cannot disable your own account."
            );
        }
    }

    /**
     * Self-modification validation for administrative corrections.
     *
     * <p><b>Difference from the standard flow:</b> corrections are not allowed
     * on one's own account. The standard flow permits self-demotion (subject to
     * the last-superadmin guard); corrections bypass hierarchy progression and
     * could move a superadmin multiple levels down in a single action. That's a
     * catastrophic-consequence scenario the standard single-step safety net
     * doesn't cover.
     *
     * <p>This method:
     * <ol>
     *   <li>Rejects self-correction outright.</li>
     *   <li>Delegates to {@link #validateSelfModification} for the standard
     *       self-promotion / self-disable checks (which are no-ops for non-self
     *       scenarios, but kept for flow symmetry with
     *       {@link #validateSyncedUserModification}).</li>
     * </ol>
     */
    private void validateSelfModificationForCorrection(
            String targetUserId,
            GroupPath currentGroup,
            GroupPath targetGroup,
            ViewerContext viewerContext
    ){
        if(isSelfModification(targetUserId, viewerContext)){
            throw new InsufficientPermissionException(
                    "You cannot perform an administrative correction on your own account. " +
                            "Use the standard update endpoint for self-demotion."
            );
        }

        // Delegate to the standard check for consistency. This is a no-op when
        // not self-modification, but keeps the flow parallel to
        // validateSyncedUserModification.
        validateSelfModification(targetUserId, currentGroup, targetGroup, null, viewerContext);
    }

    // Superadmins cannot modify other superadmins. Admins cannot modify other admins.
    // Self-modification is exempt (self-demotion is allowed).
    private void validateSameLevelProtection(
            String targetUserId,
            GroupPath currentGroup,
            GroupPath viewerGroup,
            ViewerContext viewerContext) {

        // If it's self-modification, skip same-level protection
        // This allows admins and superadmins to demote themselves
        if (isSelfModification(targetUserId, viewerContext)) {
            return;
        }

        // Superadmin peer protection
        if (currentGroup == GroupPath.SUPER_ADMINISTRATORS && viewerGroup == GroupPath.SUPER_ADMINISTRATORS) {
            throw new InsufficientPermissionException(
                    "Superadmins cannot modify other superadmin users."
            );
        }

        // Admin peer protection
        if (currentGroup == GroupPath.ADMINISTRATORS && viewerGroup == GroupPath.ADMINISTRATORS) {
            throw new InsufficientPermissionException(
                    "Admins cannot modify other admin users."
            );
        }
    }

    // Only superadmins can modify users in admin-level groups.
    private void validateSuperAdminProtection(
            List<String> currentGroups,
            ViewerContext viewerContext
    ) {
        boolean isTargetSuperAdmin = currentGroups.stream().anyMatch(
                groupPath -> GroupPath.SUPER_ADMINISTRATORS.getPath().equals(groupPath)
        );

        boolean isTargetAdmin = currentGroups.stream().anyMatch(
                groupPath -> GroupPath.ADMINISTRATORS.getPath().equals(groupPath) ||
                        GroupPath.SUPER_ADMINISTRATORS.getPath().equals(groupPath)
        );

        // Only superadmin can modify superadmin
        if (isTargetSuperAdmin && !viewerContext.isSuperAdmin()) {
            throw new InsufficientPermissionException(
                    "Only superadmin can modify a superadmin user"
            );
        }

        // Only superadmin can modify admin
        if (isTargetAdmin && !viewerContext.isAdmin()) {
            throw new InsufficientPermissionException(
                    "Only superadmin can modify an admin user"
            );
        }
    }

    // Users can only move one level up or down at a time.
    // Hierarchy progression (Rules 1.1, 1.2, 1.3)
    private void validateHierarchyProgression(
            GroupPath targetGroup,
            GroupPath targetCurrentGroup
    ) {
        if (targetGroup == null) {
            return;
        }

        // Allow no-change updates
        if (targetCurrentGroup == targetGroup) {
            return;
        }


        // Enforce single-step transitions (includes Rule 1.3)
        if (!GroupPath.isValidTransition(targetCurrentGroup, targetGroup)) {

            throw new InsufficientPermissionException(
                    String.format(
                            "Cannot move from '%s' to '%s'. Users can only progress one level at a time.",
                            targetCurrentGroup.getDisplayName(),
                            targetGroup.getDisplayName()
                    )
            );
        }


        // Rule 1.3: Professional Exception only applies for PROMOTION to MODERATORS_PROFESSIONAL
        // Block demotion to MODERATORS_PROFESSIONAL from higher tiers
        boolean isDemotionToProfessionalModerator = targetGroup == GroupPath.MODERATORS_PROFESSIONAL && GroupPath.isDemotion(targetCurrentGroup, targetGroup);



        if (isDemotionToProfessionalModerator) {
            throw new InsufficientPermissionException(
                    String.format(
                            "Cannot demote from '%s' to '%s'. Professional moderators can only be assigned as a promotion from lower tiers.",
                            targetCurrentGroup.getDisplayName(),
                            targetGroup.getDisplayName()
                    )
            );
        }


    }

    /**
     * Validates the correction-specific constraints that replace
     * {@link #validateHierarchyProgression} for administrative corrections.
     *
     * <p><b>What this method enforces:</b>
     * <ol>
     *   <li>Target must be <em>strictly below</em> the current group
     *       (hierarchy level). Equal or higher targets are rejected — corrections
     *       only move users down.</li>
     *   <li>Target must not be an admin tier ({@code ADMINISTRATORS} or
     *       {@code SUPER_ADMINISTRATORS}). Corrections land in non-admin groups
     *       — moving a user to an admin tier is a different operation (promotion,
     *       or force-assign if ever added).</li>
     *   <li>Target must not be reachable via standard transition. This prevents
     *       overlap with the standard block in {@code getGroupsForSyncedUpdate};
     *       standard-reachable transitions use the standard endpoint (which
     *       supports corrections via Model A's relabeled transitions).</li>
     * </ol>
     *
     * <p><b>Differences from {@link #validateHierarchyProgression}:</b>
     * <ul>
     *   <li>{@code validateHierarchyProgression} enforces <em>single-step</em>
     *       transitions ({@code isValidTransition}). This method allows
     *       <em>any distance</em> downward — the whole point of a correction.</li>
     *   <li>{@code validateHierarchyProgression} allows no-change updates.
     *       This method requires strict downward movement.</li>
     *   <li>{@code validateHierarchyProgression} blocks demotion to
     *       {@code MODERATORS_PROFESSIONAL} from higher tiers. This method
     *       <em>allows</em> that specific case — it's one of the primary
     *       correction scenarios.</li>
     *   <li>Both methods block the same standard-reachable overlaps, but this
     *       method's overlap check must mirror the standard block's filter
     *       exactly (including the {@code MODERATORS_PROFESSIONAL} exception).</li>
     * </ul>
     */
    private void validateAdministrativeCorrectionHierarchy(
            GroupPath targetGroup,
            GroupPath currentGroup
    ) {

        // 1. Target must be strictly below current (any distance).
        //    Unlike validateHierarchyProgression, we allow multi-step moves —
        //    that's the entire purpose of the correction endpoint.
        int currentLevel = GroupPath.getHierarchyLevel(currentGroup);
        int targetLevel = GroupPath.getHierarchyLevel(targetGroup);
        if(targetLevel >= currentLevel) {
            throw new InsufficientPermissionException(
                    String.format(
                            "Administrative correction target must be below the current group '%s'. Received: '%s'.",
                            currentGroup.getDisplayName(),
                            targetGroup.getDisplayName()
                    )
            );
        }

        // 2. Target must not be an admin tier.
        //    Corrections land in non-admin groups. Moving to an admin tier is a
        //    different operation (a promotion, or a force-assign if ever added).
        if(targetGroup == GroupPath.ADMINISTRATORS || targetGroup == GroupPath.SUPER_ADMINISTRATORS) {
            throw new InsufficientPermissionException(
                    "Administrative correction cannot target an admin tier. Use a lower tier group."
            );
        }


        // 3. Target must NOT be reachable via standard transition.
        //    Mirrors the standard block's filter exactly, including the
        //    MODERATORS_PROFESSIONAL demotion exclusion below.
        //
        //    Rule 1.3 exception: demotion to MODERATORS_PROFESSIONAL is normally
        //    blocked by validateHierarchyProgression, so it's NOT standard-reachable —
        //    meaning it's a valid correction target. The flag captures that case.
        boolean isDemotionToProfessionalModerator = targetGroup == GroupPath.MODERATORS_PROFESSIONAL && GroupPath.isDemotion(currentGroup, targetGroup);

        boolean isStandardReachable =
                currentGroup == targetGroup ||
                        (GroupPath.isValidTransition(currentGroup, targetGroup) &&
                                !(isDemotionToProfessionalModerator));


        if(isStandardReachable){
            throw new InsufficientPermissionException(
                    String.format(
                            "Target group '%s' is reachable via standard transition from '%s'. " +
                            "Use the standard update endpoint for this transition.",
                            targetGroup.getDisplayName(),
                            currentGroup.getDisplayName()
                    )
            );
        }
    }

    // Only superadmins can assign ADMINISTRATORS or SUPER_ADMINISTRATORS.
    private void validateGroupAssignmentPermission(GroupPath targetGroup,  GroupPath targetCurrentGroup, ViewerContext viewerContext) {

        if (targetGroup != null) {

            // Skip validation if no actual group change (self-update with same group)
            if(targetGroup == targetCurrentGroup){
                return;
            }

            if (!GroupPath.isSuperAdminOnlyGroup(targetGroup, viewerContext)) {
                throw new InsufficientPermissionException(
                        String.format("Only superadmins can assign the '%s' group.",
                                targetGroup.getDisplayName())
                );
            }

        }

    }

    // Prevents removal of the last active superadmin.
    // This is a defensive safety net - under normal operation, superadmin modifications
    // are blocked by other validation methods upstream.
    // Last-user safeguard (Rules 4.1, 4.2)
    private Mono<List<String>> validateLastUserSafeguard(
            GroupPath targetGroup,
            Boolean isEnabled,
            List<String> currentGroups
    ) {
        boolean isTargetSuperAdmin = currentGroups.stream().anyMatch(
                groupPath -> GroupPath.SUPER_ADMINISTRATORS.getPath().equals(groupPath)
        );

        if (!isTargetSuperAdmin) {
            return Mono.just(currentGroups);
        }

        // Check if this is a destructive action
        boolean isDestructiveAction = false;

        if (targetGroup != null) {
            if (targetGroup != GroupPath.SUPER_ADMINISTRATORS) {
                isDestructiveAction = true;
            }
        }

        if (isEnabled != null  && !isEnabled) {
            isDestructiveAction = true;
        }

        if (!isDestructiveAction) {
            return Mono.just(currentGroups);
        }

        // Safety net: prevent removing the last superadmin
        return countActiveSuperAdmins()
                .flatMap(activeCount -> {
                    if (activeCount <= 1) {
                        return Mono.error(new SystemIntegrityException(
                                String.format(
                                        "Cannot remove the last active superadmin. " +
                                                "At least one superadmin must remain active. (Active superadmins: %d)",
                                        activeCount
                                )
                        ));
                    }
                    return Mono.just(currentGroups);
                });
    }

    // Counts active superadmins (in SUPER_ADMINISTRATORS group and enabled)
    private Mono<Integer> countActiveSuperAdmins() {
        return Mono.fromCallable(() -> {
            List<UserRepresentation> superAdmins = adminManager.getUsersInGroups(
                    GroupPath.SUPER_ADMINISTRATORS
            );
            return (int) superAdmins.stream()
                    .filter(UserRepresentation::isEnabled)
                    .count();
        }).subscribeOn(Schedulers.boundedElastic());
    }

    // Checks if the viewer is modifying themselves
    private boolean isSelfModification(String targetUserId, ViewerContext viewerContext) {
        return targetUserId.equals(viewerContext.getUserId());
    }

    // ============================================================
    // SHARED UPDATE LOGIC
    // ============================================================

    /**
     * Applies user updates to Keycloak.
     * Handles both group and enabled status changes.
     * This is the shared update logic used by both pending and synced user flows.
     */
    private Mono<KeycloakUserDto> applyUserUpdatesInKeycloak(
            String userId,
            GroupContext context,
            GroupChange groupChange,
            EnabledChange enabledChange,
            UserRepresentation userRep,
            List<String> currentGroups,
            ViewerContext viewerContext
    ){
        // Capture original values before modification
        Boolean originalEnabled = userRep.isEnabled();

        return Mono.fromCallable(() -> {
            // Handle enabled status change
            boolean isEnabledChanged = enabledChange != null && setIfChangedStrict(
                    enabledChange.isEnabled(),
                    userRep.isEnabled(),
                    userRep::setEnabled
            );

            // Handle group change
            boolean isGroupChanged = false;

            if (groupChange != null && groupChange.group() != null) {
                GroupPath targetGroupPath = groupChange.group();

                String targetGroupPathStr = targetGroupPath.getPath();
                isGroupChanged = currentGroups.isEmpty()
                        || !currentGroups.contains(targetGroupPathStr);

                if (isGroupChanged) {
                    adminManager.assignUserToGroup(userId, targetGroupPath);
                    log.info("Updated group for user {} to {}", userId, targetGroupPathStr);
                }
            }

            // Update Keycloak if anything changed
            if (isEnabledChanged || isGroupChanged) {
                adminManager.updateUser(userRep);
                log.info("Successfully updated profile for user ID: {}", userId);
            } else {
                log.debug("No profile changes detected for user ID: {}", userId);
            }

            return keycloakUserDtoMapper.mapToKeycloakUserDto(userRep);
        }).subscribeOn(Schedulers.boundedElastic())
                .flatMap(keycloakUserDto -> logAuditChanges(context, groupChange, enabledChange, originalEnabled, currentGroups, keycloakUserDto, viewerContext));

    }

    private Mono<KeycloakUserDto> logAuditChanges(
            GroupContext context,
            GroupChange groupChange,
            EnabledChange enabledChange,
            Boolean originalEnabled,
            List<String> currentGroups,
            KeycloakUserDto keycloakUserDto,
            ViewerContext viewerContext
    ){

        Mono<Void> auditLogging = Mono.empty();

        UUID logUserId= UUID.fromString(keycloakUserDto.userId());
        UUID performedBy =  UUID.fromString(viewerContext.getUserId());

        if (groupChange != null && groupChange.group() != null) {
            GroupPath targetGroupPath = groupChange.group();

            String targetGroupPathStr = targetGroupPath.getPath();
            boolean isGroupChanged = currentGroups.isEmpty()
                    || !currentGroups.contains(targetGroupPathStr);

            if(isGroupChanged){

                auditLogging = auditLogging.then(
                        userAuditService.logGroupChange(
                                logUserId,
                                context,
                                GroupPath.getPrimaryGroup(currentGroups),
                                targetGroupPath,
                                performedBy,
                                groupChange.reasonKey(),
                                groupChange.customReason())
                ).then();

            }

        }

        if(enabledChange != null && enabledChange.isEnabled() != null){
            boolean isEnabledChanged = !originalEnabled.equals(enabledChange.isEnabled());

            if(isEnabledChanged){

                auditLogging = auditLogging.then(
                        userAuditService.logEnabledChange(
                                logUserId,
                                originalEnabled,
                                enabledChange.isEnabled(),
                                performedBy,
                                enabledChange.reasonKey(),
                                enabledChange.customReason()
                        )
                ).then();
            }

        }

        return auditLogging.thenReturn(keycloakUserDto);

    }


    /**
     * Applies user updates to Keycloak.
     * Handles both group and enabled status changes.
     * This is the shared update logic used by both pending and synced user flows.
     */
    private Mono<KeycloakUserDto> applyAdministrativeGroupChange(
            String userId,
            GroupChange groupChange,
            List<String> currentGroups,
            ViewerContext viewerContext
    ){
        return Mono.fromCallable(() -> {

                    // Assign the new group
                    GroupPath targetGroupPath = groupChange.group();

                    adminManager.assignUserToGroup(userId, targetGroupPath);
                    log.info("Administrative group correction for user {} to {}", userId, targetGroupPath);

                    // Re - fetch the user to get the updated state
                    UserRepresentation userRep = adminManager.findUserByUserId(userId)
                            .orElseThrow(UserDoesNotExistException::new);


                    return keycloakUserDtoMapper.mapToKeycloakUserDto(userRep);
                }).subscribeOn(Schedulers.boundedElastic())
                .flatMap(keycloakUserDto ->
                        userAuditService.logAdministrativeCorrection(
                                UUID.fromString(userId),
                                GroupPath.getPrimaryGroup(currentGroups),
                                groupChange.group(),
                                UUID.fromString(viewerContext.getUserId()),
                                groupChange.reasonKey(),
                                groupChange.customReason()
                        ).thenReturn(keycloakUserDto)
                );

    }


    private void validateAuditReasons(
            GroupContext context,
            List<String> currentGroups,
            GroupChange groupChange,
            EnabledChange enabledChange
    ) {
        if (groupChange != null && groupChange.group() != null) {
            validateReasonProvided(
                    groupChange.reasonKey(),
                    groupChange.customReason(),
                    "group changes"
            );

            GroupPath currentGroup = GroupPath.getPrimaryGroup(currentGroups);
            GroupPath targetGroup = groupChange.group();
            Set<UserAuditAction> expectedActions = UserAuditAction.forGroupChange(context, currentGroup, targetGroup);

            validateReasonMatchesAction(
                    groupChange.reasonKey(),
                    expectedActions,
                    currentGroup,
                    targetGroup,
                    context
            );
        }

        if (enabledChange != null && enabledChange.isEnabled() != null) {
            validateReasonProvided(
                    enabledChange.reasonKey(),
                    enabledChange.customReason(),
                    "enabled status changes"
            );

            UserAuditAction expectedAction = UserAuditAction.forEnabledChange(enabledChange.isEnabled());

            validateReasonMatchesAction(
                    enabledChange.reasonKey(),
                    Set.of(expectedAction),
                    null,   // enabled changes have no current group
                    null,   // enabled changes have no target group
                    context
            );
        }
    }


    /**
     * Validates that a reason is provided (template or custom).
     */
    private void validateReasonProvided(
            UserAuditReasonKey reasonKey,
            String customReason,
            String action
    ){
        // Skip validation if not required
        if (!AppConstants.REQUIRE_REASON_FOR_ADMIN_CHANGES) {
            return;
        }

        boolean hasTemplate = reasonKey != null;
        boolean hasCustom = customReason != null && !customReason.isBlank();

        if(!hasTemplate && !hasCustom){
            throw new ApiException(
                    String.format("A reason is required for %s", action),
                    ErrorCode.VALIDATION_FAILED
            );
        }

    }

    /**
     * Validates that a selected reason matches the action type, current group,
     * target group, and operation context.
     *
     * <p>{@code currentGroup} and {@code targetGroup} may be {@code null} when
     * the caller does not have that dimension available. Constrained reasons
     * will fail validation if the corresponding dimension is null (see
     * {@link UserAuditReasonKey#isValidForCurrentGroup} and
     * {@link UserAuditReasonKey#isValidForTargetGroup}).
     */
    private void validateReasonMatchesAction(
            UserAuditReasonKey reasonKey,
            Set<UserAuditAction> expectedActions,
            GroupPath currentGroup,
            GroupPath targetGroup,
            GroupContext context
    ) {
        if (reasonKey == null) {
            return; // No reason selected, valid
        }

        // Empty expected actions means no transition is applicable (e.g., same-group).
        if(expectedActions.isEmpty()){
            throw new ApiException(
                    String.format(
                            "Selected reason '%s' was provided, but no group change is being performed. " +
                                    "Either provide a target group different from the current group, " +
                                    "or omit the reason.",
                            reasonKey
                    ),
                    ErrorCode.VALIDATION_FAILED
            );
        }

        // Check action type
        if (!expectedActions.contains(reasonKey.getActionType())) {
            throw new ApiException(
                    String.format(
                            "Selected reason '%s' is for action type '%s', but the operation expects one of '%s'.",
                            reasonKey,
                            reasonKey.getActionType(),
                            expectedActions
                    ),
                    ErrorCode.VALIDATION_FAILED
            );
        }

        // Check current group constraint
        if (!reasonKey.isValidForCurrentGroup(currentGroup)) {
            throw new ApiException(
                    String.format(
                            "Selected reason '%s' is not valid from current group '%s'.",
                            reasonKey,
                            currentGroup != null ? currentGroup.getDisplayName() : "(unknown)"
                    ),
                    ErrorCode.VALIDATION_FAILED
            );
        }

        // Check target group constraint
        if (!reasonKey.isValidForTargetGroup(targetGroup)) {
            throw new ApiException(
                    String.format(
                            "Selected reason '%s' is not valid for target group '%s'.",
                            reasonKey,
                            targetGroup != null ? targetGroup.getDisplayName() : "(unknown)"
                    ),
                    ErrorCode.VALIDATION_FAILED
            );
        }

        // Check operation context constraint
        if (!reasonKey.isValidForContext(context)) {
            throw new ApiException(
                    String.format(
                            "Selected reason '%s' is not valid for the '%s' operation context.",
                            reasonKey,
                            context != null ? context.getDisplayName() : "(unknown)"
                    ),
                    ErrorCode.VALIDATION_FAILED
            );
        }
    }

}
