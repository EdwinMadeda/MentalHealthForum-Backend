package com.mentalhealthforum.mentalhealthforum_backend.service;

import com.mentalhealthforum.mentalhealthforum_backend.dto.*;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser.*;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserResponse;
import reactor.core.publisher.Mono;

import java.util.List;

public interface AdminUserService {

    Mono<OperationResponse<AdminCreateUserResponse>> createUserAsAdmin(AdminCreateUserRequest request, ViewerContext viewerContext);

    Mono<OperationResponse<AdminCreateUserResponse>> reissueAdminInvitation(String userId, ReissueInvitationRequest request, ViewerContext viewerContext);

    Mono<OperationResponse<PendingAdminInviteResponse>> updatePendingAdminInvite(String userId, UpdatePendingAdminInviteRequest request, ViewerContext viewerContext);

    Mono<OperationResponse<UserResponse>> updateUserAsAdmin(String userId, AdminUpdateUserRequest request, ViewerContext viewerContext);

    Mono<OperationResponse<UserResponse>> administrativeCorrection(String userId, AdministrativeCorrectionRequest request, ViewerContext viewerContext);

    Mono<Void> revokeInvitation(String userId, RevokeInvitationRequest revokeInvitationRequest, ViewerContext viewerContext);

    Mono<List<AssignableGroup>> getAssignableGroups(GroupContext context, String userId, ViewerContext viewerContext);

    Mono<AdminUserDetailsDto<UserResponse>> getAdminUserDetails(String userId, ViewerContext viewerContext);

    Mono<AdminUserDetailsDto<PendingAdminInviteResponse>> getPendingInviteDetails(String userId, ViewerContext viewerContext);

    Mono<List<AvailableAction>> getAvailableActions(GroupContext context, String userId, ViewerContext viewerContext);

}
