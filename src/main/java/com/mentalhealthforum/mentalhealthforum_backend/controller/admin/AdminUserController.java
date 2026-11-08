package com.mentalhealthforum.mentalhealthforum_backend.controller.admin;

import com.mentalhealthforum.mentalhealthforum_backend.dto.*;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser.*;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserResponse;
import com.mentalhealthforum.mentalhealthforum_backend.enums.GroupPath;
import com.mentalhealthforum.mentalhealthforum_backend.enums.OnboardingStage;
import com.mentalhealthforum.mentalhealthforum_backend.enums.RealmRole;
import com.mentalhealthforum.mentalhealthforum_backend.enums.UserAuditAction;
import com.mentalhealthforum.mentalhealthforum_backend.enums.listings.AppUserSortField;
import com.mentalhealthforum.mentalhealthforum_backend.enums.listings.PendingInviteSortField;
import com.mentalhealthforum.mentalhealthforum_backend.enums.listings.UserHistorySortField;
import com.mentalhealthforum.mentalhealthforum_backend.service.*;
import com.mentalhealthforum.mentalhealthforum_backend.service.impl.AccountPurgeSchedulerService;
import com.mentalhealthforum.mentalhealthforum_backend.service.impl.UserAuditService;

import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private static final Logger log = LoggerFactory.getLogger(AdminUserController.class);

    private static final String MANUAL_FALLBACK_MESSAGE = "Please provide the temporary credentials below to the user manually.";

    private final AdminUserService adminUserService;
    private final AppUserService appUserService;
    private final AdminInvitationService adminInvitationService;
    private final UserAuditService userAuditService;
    private final AccountPurgeSchedulerService accountPurgeSchedulerService;
    private final JwtClaimsExtractor jwtClaimsExtractor;

    public AdminUserController(
            AdminUserService adminUserService,
            AppUserService appUserService,
            AdminInvitationService adminInvitationService,
            UserAuditService userAuditService,
            AccountPurgeSchedulerService accountPurgeSchedulerService,
            JwtClaimsExtractor jwtClaimsExtractor) {
        this.adminUserService = adminUserService;
        this.appUserService = appUserService;
        this.adminInvitationService = adminInvitationService;
        this.userAuditService = userAuditService;
        this.accountPurgeSchedulerService = accountPurgeSchedulerService;
        this.jwtClaimsExtractor = jwtClaimsExtractor;
    }

    /**
     * ADMIN-ONLY: Creates a new user with admin privileges.

     * Different from self-registration:
     * - Auto-generates password (returns in response)
     * - Sets pending actions for onboarding
     * - Allows explicit group assignment
     * - Returns invitation details for manual sending

     * Security: Requires ADMIN role or equivalent privilege.
     *
     * @param jwt Authentication token for authorization check
     * @param request User creation details including group assignment
     * @return Created user response with temporary credentials
     */
    @PostMapping("/create")
    public Mono<ResponseEntity<StandardSuccessResponse<OperationResponse<AdminCreateUserResponse>>>> createUserAsAdmin(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AdminCreateUserRequest request){

        log.info("Admin creating user: email = {}, group = {}", request.email(), request.group().getPath());

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);

        return adminUserService.createUserAsAdmin(request, viewerContext)
                .map(operationResponse -> {

                    // Build Success response
                    String message = "User created successfully. %s".formatted(
                            operationResponse.result().emailSent()
                                    ? "An invitation email with temporary credentials has been sent to the user."
                                    : request.sendInvitationEmail()
                                      ? "The invitation email failed to send. " + MANUAL_FALLBACK_MESSAGE
                                      : MANUAL_FALLBACK_MESSAGE);


                    StandardSuccessResponse<OperationResponse<AdminCreateUserResponse>> successResponse =
                            new StandardSuccessResponse<>(message, operationResponse);

                    // Return 201 Created with response body
                    return ResponseEntity.status(HttpStatus.CREATED).body(successResponse);
                });
    }

    @PostMapping("/pending-invites/{userId}/reissue-invite")
    public Mono<ResponseEntity<StandardSuccessResponse<OperationResponse<AdminCreateUserResponse>>>> reissueInvitation(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId,
            @Valid @RequestBody ReissueInvitationRequest reissueInvitationRequest){

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);

        return adminUserService.reissueAdminInvitation(String.valueOf(userId), reissueInvitationRequest, viewerContext)
                .map( operationResponse -> {

                    String message = "Invitation reissued successfully. %s".formatted(
                            operationResponse.result().emailSent()
                                    ? "An Invitation email with temporary credentials has been sent to the user."
                                    : reissueInvitationRequest.sendInvitationEmail() ?
                                      "The invitation email failed to send. " + MANUAL_FALLBACK_MESSAGE
                                      : MANUAL_FALLBACK_MESSAGE);


                    return ResponseEntity.ok(new StandardSuccessResponse<>(message, operationResponse));

                });
    }


    @GetMapping("/pending-invites")
    public Mono<ResponseEntity<StandardSuccessResponse<PaginatedResponse<PendingAdminInviteResponse>>>> getPendingInvites(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) GroupPath[] groups,
            @RequestParam(required = false, name = "invited_by_user_id") UUID invitedByUserId,
            @RequestParam(required = false, name = "onboarding_stage") OnboardingStage onboardingStage,
            @RequestParam(required = false, name = "is_enabled") Boolean isEnabled,
            @RequestParam(required = false, name = "search") String search,
            @RequestParam(defaultValue = "DATE_CREATED", name = "sort_by") PendingInviteSortField sortBy,
            @RequestParam(required = false, name = "sort_direction") String sortDirection
    ) {
        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);
        return adminInvitationService.getPendingInvites(page, size, groups, invitedByUserId, onboardingStage, isEnabled, search, sortBy, sortDirection, viewerContext)
                .map(paginated -> ResponseEntity.ok(
                        new StandardSuccessResponse<>("Pending invitations retrieved.", paginated)
                ));
    }


    @GetMapping("/pending-invites/{userId}")
    public Mono<ResponseEntity<StandardSuccessResponse<AdminUserDetailsDto<PendingAdminInviteResponse>>>> getPendingInviteDetails(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId){

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);
        return adminUserService.getPendingInviteDetails(String.valueOf(userId), viewerContext)
                .map(pendingInviteDetails -> ResponseEntity.ok(
                        new StandardSuccessResponse<>("Pending invite details retrieved", pendingInviteDetails)
                ));
    }

    @PatchMapping("/pending-invites/{userId}")
    public Mono<ResponseEntity<StandardSuccessResponse<OperationResponse<PendingAdminInviteResponse>>>> updatePendingInvite(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId,
            @Valid @RequestBody UpdatePendingAdminInviteRequest updatePendingAdminInviteRequest){

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);

        return adminUserService.updatePendingAdminInvite(userId.toString(), updatePendingAdminInviteRequest, viewerContext)
                .map(operationResponse -> {

                    StandardSuccessResponse<OperationResponse<PendingAdminInviteResponse>> successResponse =
                            new StandardSuccessResponse<>("Pending admin Invite updated successfully", operationResponse);

                    return ResponseEntity.ok(successResponse);

                });
    }

    @PatchMapping("/{userId}")
    public Mono<ResponseEntity<StandardSuccessResponse<OperationResponse<UserResponse>>>> updateUserAsAdmin(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId,
            @Valid @RequestBody AdminUpdateUserRequest adminUpdateUserRequest){

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);

        return adminUserService.updateUserAsAdmin(String.valueOf(userId), adminUpdateUserRequest, viewerContext)
                .map(operationResponse -> {

                    StandardSuccessResponse<OperationResponse<UserResponse>> successResponse =
                            new StandardSuccessResponse<>("User details updated successfully", operationResponse);

                    return ResponseEntity.ok(successResponse);

                });

    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @PostMapping("/{userId}/administrative-correction")
    public Mono<ResponseEntity<StandardSuccessResponse<OperationResponse<UserResponse>>>> administrativeCorrection(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId,
            @Valid @RequestBody AdministrativeCorrectionRequest administrativeCorrectionRequest){

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);

        return adminUserService.administrativeCorrection(String.valueOf(userId), administrativeCorrectionRequest, viewerContext)
                .map(operationResponse -> {

                    StandardSuccessResponse<OperationResponse<UserResponse>> successResponse =
                            new StandardSuccessResponse<>(
                                    "Administrative correction applied successfully. "
                                            + "The user's group has been adjusted outside of standard hierarchy",
                                    operationResponse
                            );

                    return ResponseEntity.ok(successResponse);

                });

    }

    @PatchMapping("/pending-invites/{userId}/revoke")
    public Mono<ResponseEntity<StandardSuccessResponse<Void>>> revokeInvitation(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId,
            @Valid @RequestBody RevokeInvitationRequest revokeInvitationRequest){
        log.info("Admin revoking invitation for user ID: {}", userId);

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);

        return adminUserService.revokeInvitation(String.valueOf(userId), revokeInvitationRequest, viewerContext)
                .thenReturn(ResponseEntity.ok(
                        new StandardSuccessResponse<>("Invitation revoked and user deleted successfully.", null)
                ));
    }


    @PostMapping("/purge-expired")
    public Mono<ResponseEntity<StandardSuccessResponse<Integer>>> purgeExpiredAccounts(){
        return accountPurgeSchedulerService.purgeExpiredAccounts()
                .map(count  -> ResponseEntity.ok(
                        new StandardSuccessResponse<>(
                                String.format("Purge for %s expired accounts triggered successfully. ", count)
                        )
                ));
    }

    @GetMapping
    public Mono<ResponseEntity<StandardSuccessResponse<PaginatedResponse<UserResponse>>>> getAllUsers(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "true", name = "current_user_first") boolean currentUserFirst,
            @RequestParam(required = false, name = "is_active")  Boolean isActive,
            @RequestParam(required = false, name = "is_connected")  Boolean isConnected,
            @RequestParam(required = false) RealmRole[] roles,
            @RequestParam(required = false) GroupPath[] groups,
            @RequestParam(required = false, name = "is_enabled") Boolean isEnabled,
            @RequestParam(required = false, name = "search") String search,
            @RequestParam(defaultValue = "DISPLAY_NAME", name = "sort_by") AppUserSortField sortBy,
            @RequestParam(required = false, name = "sort_direction") String sortDirection
    ){

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);

        return appUserService.getAllAppUsersWithContext(page, size, currentUserFirst, isActive, isConnected, roles, groups, isEnabled, search, sortBy, sortDirection, viewerContext)
                .map(paginatedUsers -> {
                    String message = "User records retrieved successfully.";
                    StandardSuccessResponse<PaginatedResponse<UserResponse>> response = new StandardSuccessResponse<>(message, paginatedUsers);
                    return ResponseEntity.ok(response);
                });
    }

    @GetMapping("/{userId}")
    public Mono<ResponseEntity<StandardSuccessResponse<AdminUserDetailsDto<UserResponse>>>> getUserDetails(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId){

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);

        return adminUserService.getAdminUserDetails(String.valueOf(userId), viewerContext)
                .map(adminUserDetails -> ResponseEntity.ok(
                        new StandardSuccessResponse<>("User details details retrieved", adminUserDetails)
                ));
    }

    /**
     * Returns available groups for a given operation context.
     * This endpoint provides context-aware dropdown options for the frontend.
     */
    @GetMapping("/groups/assignable")
    public Mono<ResponseEntity<StandardSuccessResponse<List<AssignableGroup>>>> getAssignableGroups(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam GroupContext groupContext,
            @RequestParam(required = false) String userId
            ) {

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);

        return adminUserService.getAssignableGroups(groupContext, userId, viewerContext)
                .map(availableGroups -> ResponseEntity.ok(
                            new StandardSuccessResponse<>("Available groups retrieved successfully", availableGroups)
                    )
                );
    }

    @GetMapping("/actions/available")
    public Mono<ResponseEntity<StandardSuccessResponse<List<AvailableAction>>>> getAvailableActions(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam GroupContext groupContext,
            @RequestParam(required = false) String userId
    ) {

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);

        return adminUserService.getAvailableActions(groupContext, userId, viewerContext)
                .map(availableActions -> ResponseEntity.ok(
                                new StandardSuccessResponse<>("Available actions retrieved successfully", availableActions)
                        )
                );
    }



    @GetMapping("/audit/reasons")
    public Mono<ResponseEntity<StandardSuccessResponse<List<UserAuditReasonDefinitionGroupedDto>>>> getReasonDefinitions(){
        return userAuditService.getAllReasonDefinitions()
                .map(reasonDefinitions ->  ResponseEntity.ok(
                        new StandardSuccessResponse<>("Reason definitions retrieved successfully", reasonDefinitions)
                ));

    }

    @GetMapping("/{userId}/history")
    public Mono<ResponseEntity<StandardSuccessResponse<List<UserHistoryEntry>>>> getUserHistory(
            @PathVariable UUID userId,
            @AuthenticationPrincipal Jwt jwt
    ){

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);
        return userAuditService.getUserHistoryList(userId, viewerContext)
                .collectList()
                .map(userAuditReasonDefinitionDto -> ResponseEntity.ok(
                    new StandardSuccessResponse<>("User history retrieved successfully", userAuditReasonDefinitionDto)
                ));

    }

    @GetMapping("/history")
    public Mono<ResponseEntity<StandardSuccessResponse<PaginatedResponse<UserHistoryEntry>>>> getUserHistoryPaginated(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false, name = "user_id") UUID userId,
            @RequestParam(required = false, name = "performed_by")  UUID performedBy,
            @RequestParam(required = false, name = "action_types")  UserAuditAction[] actionTypes,
            @RequestParam(required = false, name = "search") String search,
            @RequestParam(defaultValue = "DATE_CREATED", name = "sort_by") UserHistorySortField sortBy,
            @RequestParam(required = false, name = "sort_direction") String sortDirection
    ){

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);
        return userAuditService.getUserHistoryPaginated(page, size, userId, performedBy, actionTypes, search, sortBy, sortDirection, viewerContext)
                .map(userHistoryEntry -> {
                    String message = "User history records retrieved successfully.";
                    StandardSuccessResponse<PaginatedResponse<UserHistoryEntry>> response = new StandardSuccessResponse<>(message, userHistoryEntry);
                    return ResponseEntity.ok(response);
                });
    }

}
