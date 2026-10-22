package com.mentalhealthforum.mentalhealthforum_backend.service;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.ViewerContext;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.timezone.TimezoneDetails;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserResponse;
import com.mentalhealthforum.mentalhealthforum_backend.enums.GroupPath;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ProfileAccess;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ProfileVisibility;
import com.mentalhealthforum.mentalhealthforum_backend.enums.RealmRole;
import com.mentalhealthforum.mentalhealthforum_backend.model.AppUserEntity;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

@Component
public class UserResponseMapper {

    private final TimezoneService timezoneService;

    public UserResponseMapper(TimezoneService timezoneService) {
        this.timezoneService = timezoneService;
    }

    // ---------------------  public entry points ---------------------------
    public UserResponse mapUserBasedOnContext(AppUserEntity targetUser, ViewerContext viewerContext) {
        if(viewerContext == null){
            return  toPublicUserResponse(targetUser);
        }

        boolean isSelf = Boolean.TRUE.equals(targetUser.getIsSelf()) ||
                (viewerContext.getUserId() != null &&
                        viewerContext.getUserId().equals(targetUser.getKeycloakId().toString()));


        return isSelf
                ? toSelfResponse(targetUser)
                : toOtherResponse(targetUser, viewerContext);
    }

    public UserResponse toSelfResponse(AppUserEntity targetUser){
        UserResponse response = buildBaseResponse(targetUser, true);
        setPrivateFields(response, targetUser);
        response.setProfileVisibility(targetUser.getProfileVisibility().toDetail());
        response.setProfileAccess(ProfileAccess.FULL);
        return response;
    }

    // --------------------- private entry points ---------------------------

    private UserResponse toPublicUserResponse(AppUserEntity targetUser){
        return buildBaseResponse(targetUser, false);
    }

    private UserResponse toOtherResponse(AppUserEntity targetUser, ViewerContext viewerContext){
        UserResponse response = buildBaseResponse(targetUser, false);
        response.setUsername(null);
        response.setEmail(null);
        response.setPendingEmail(null);

        // Admin transparency: viewer or target is admin/moderator show all extended fields
        if(isAdminOrModerator(targetUser, viewerContext)){
            setExtendedFields(response, targetUser);
            response.setProfileVisibility(targetUser.getProfileVisibility().toDetail());
            response.setProfileAccess(ProfileAccess.FULL);

            if(viewerContext.isAdmin()){
                response.setIsOnboarding(targetUser.isOnboarding());
                response.setLastLoginAt(targetUser.getLastLoginAt());
                response.setAccountStatus(targetUser.getAccountStatus().toDetail());
                response.setIsEnabled(targetUser.getIsEnabled());
            }

            return response;
        }

        // Respect the entity's effective visibility (already forced for admins/moderators)
        return applyPrivacyForOther(response, targetUser);
    }

    // ---------- private builders ----------

    private UserResponse buildBaseResponse(AppUserEntity appUser, boolean isSelf) {

        // Map raw roles to rich enum detail responses
        List<EnumDetailResponse> roleDetails = Arrays.stream(RealmRole.fromRoleNames(appUser.getRoles()))
                .map(RealmRole::toDetail)
                .toList();

        // Map raw groups to rich enum detail responses
        List<EnumDetailResponse> groupDetails = Arrays.stream(GroupPath.fromPaths(appUser.getGroups()))
                .map(GroupPath::toDetail)
                .toList();

        UserResponse response = new UserResponse(
                appUser.getKeycloakId(),
                appUser.getDateJoined(),
                isSelf,
                appUser.getDisplayName(),
                appUser.getPostsCount(),
                appUser.getReputationScore(),
                appUser.getLastActiveAt(),
                appUser.getLastPostedAt(),
                appUser.isActive(),
                roleDetails,
                groupDetails
        );
        response.setInitials(appUser.getInitials());
        return response;
    }

    private void setPrivateFields(UserResponse response, AppUserEntity appUser) {
        response.setUsername(appUser.getUsername());
        response.setEmail(appUser.getEmail());
        response.setFirstName(appUser.getFirstName());
        response.setLastName(appUser.getLastName());
        response.setAvatarUrl(appUser.getAvatarUrl());
        response.setBio(appUser.getBio());
        response.setTimezone(appUser.getTimezone());
        setTimezoneDetails(response, appUser);
        response.setLanguage(appUser.getLanguage());
        response.setPendingEmail(appUser.getPendingEmail());
        response.setIsOnboarding(appUser.isOnboarding());
        response.setLastLoginAt(appUser.getLastLoginAt());
        response.setAccountStatus(appUser.getAccountStatus().toDetail());
    }

    private void setExtendedFields(UserResponse response, AppUserEntity appUser) {
        response.setFirstName(appUser.getFirstName());
        response.setLastName(appUser.getLastName());
        response.setAvatarUrl(appUser.getAvatarUrl());
        response.setBio(appUser.getBio());
        response.setTimezone(appUser.getTimezone());
        setTimezoneDetails(response, appUser);
        response.setLanguage(appUser.getLanguage());
    }

    private UserResponse applyPrivacyForOther(UserResponse response, AppUserEntity targetUser) {

        /**
         * Historical Context & Field Projection Rules:

         * In earlier implementations, extended field projection was evaluated in Java
         * using the switch block below. While core access checks have migrated to the
         * database routine (is_profile_visible), this logic documents the field-level
         * evaluation model:

         * - MEMBERS_ONLY:   Visible to all logged-in members -> render extended fields.
         * - CONNECTED_ONLY: Visible to connected members -> render extended fields only if isConnected == true.
         * - PRIVATE:        Strict privacy -> hide extended fields for third parties, regardless of connection state.

         * Note on Privileged Overrides:
         * Self-queries (isSelf == true) and administrative/moderator overrides bypass
         * third-party visibility checks and receive full profile projections.
         *
         * <pre>{@code
         * // Legacy Evaluation Pattern (for reference):
         * ProfileVisibility effectiveVisibility = targetUser.getProfileVisibility();
         * boolean showExtendedFields = switch (effectiveVisibility) {
         *     case MEMBERS_ONLY -> true;
         *     case CONNECTED_ONLY -> Boolean.TRUE.equals(targetUser.getIsConnected());
         *     case PRIVATE -> false;
         * };
         * }</pre>
         */

        if(Boolean.TRUE.equals(targetUser.getIsProfileVisible())){
            setExtendedFields(response, targetUser);
            response.setProfileVisibility(targetUser.getProfileVisibility().toDetail());
            response.setProfileAccess(ProfileAccess.FULL);
        }
        else{
            // PRIVATE (or unexpected) - hide everything
            response.setFirstName(null);
            response.setLastName(null);
            response.setAvatarUrl(null);
            response.setBio(null);
            response.setTimezone(null);
            response.setTimezoneDetails(null);
            response.setLanguage(null);
            response.setProfileVisibility(ProfileVisibility.PRIVATE.toDetail());
            response.setProfileAccess(ProfileAccess.RESTRICTED);
        }

        return response;
    }

    // ---------- helpers ----------

    private void setTimezoneDetails(UserResponse response, AppUserEntity appUser) {
        if (appUser.getTimezone() != null) {
            TimezoneDetails details = timezoneService.getTimezoneDetails(appUser.getTimezone());
            response.setTimezoneDetails(details);
        } else {
            response.setTimezoneDetails(null);
        }
    }

    private boolean isAdminOrModerator(AppUserEntity targetUser, ViewerContext viewer) {
        return targetUser.isModeratorOrAdmin() || viewer.isModeratorOrAdmin();
    }

    
}
