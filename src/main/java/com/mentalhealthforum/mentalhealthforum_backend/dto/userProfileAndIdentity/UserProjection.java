package com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity;

import com.mentalhealthforum.mentalhealthforum_backend.dto.ViewerContext;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserDetails;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ProfileAccess;
import com.mentalhealthforum.mentalhealthforum_backend.service.AnonymousNameGenerator;
import com.mentalhealthforum.mentalhealthforum_backend.service.UserDisplayComputable;

import java.time.Instant;
import java.util.UUID;

public record UserProjection (
    UUID keycloak_id,
    String first_name,
    String last_name,
    String username,
    String display_name,
    String avatar_url,
    Instant last_active_at,
    Boolean is_visible
) implements UserDisplayComputable {

    public UserDetails toUserDetails(ViewerContext viewerContext) {

        if(!Boolean.TRUE.equals(is_visible)){
            return toRestrictedUserDetails(viewerContext);
        }

        return UserDetails.builder()
                .userId(keycloak_id)
                .displayName(getPublicIdentifier())
                .avatarUrl(avatar_url)
                .initials(getInitials())
                .lastActiveAt(last_active_at)
                .isSelf(isSelf(viewerContext))
                .profileAccess(ProfileAccess.FULL)
                .build();
    }

    public UserDetails toMinimalUserDetails(ViewerContext viewerContext) {
        if(!Boolean.TRUE.equals(is_visible)){
            return toRestrictedUserDetails(viewerContext);
        }

        return UserDetails.builder()
                .userId(keycloak_id)
                .displayName(getPublicIdentifier())
                .avatarUrl(avatar_url)
                .initials(getInitials())
                .isSelf(isSelf(viewerContext))
                .profileAccess(ProfileAccess.FULL)
                .build();
    }

    private UserDetails toRestrictedUserDetails(ViewerContext viewerContext) {
        return UserDetails.builder()
                .userId(keycloak_id)
                .displayName(getPublicIdentifier())
                .initials(getInitials())
                .isSelf(isSelf(viewerContext))
                .profileAccess(ProfileAccess.RESTRICTED)
                .build();
    }

    public UserDetails toAnonymousUserDetails(Boolean isAnonymous, String anonymousIdentifier, ViewerContext viewerContext){

        if(Boolean.TRUE.equals(isAnonymous)){
            return UserDetails.builder()
                    .userId(canViewAnonymous(viewerContext) ? keycloak_id : null)
                    .displayName(anonymousIdentifier)
                    .initials(AnonymousNameGenerator.deriveAnonymousInitials(anonymousIdentifier))
                    .isSelf(isSelf(viewerContext))
                    .profileAccess(ProfileAccess.ANONYMOUS)
                    .build();
        }

        return toUserDetails(viewerContext);

    }

    public UserDetails toAnonymousMinimalUserDetails(Boolean isAnonymous, String anonymousIdentifier, ViewerContext viewerContext){

        if(Boolean.TRUE.equals(isAnonymous)){
            return UserDetails.builder()
                    .userId(canViewAnonymous(viewerContext) ? keycloak_id : null)
                    .displayName(anonymousIdentifier)
                    .initials(AnonymousNameGenerator.deriveAnonymousInitials(anonymousIdentifier))
                    .isSelf(isSelf(viewerContext))
                    .profileAccess(ProfileAccess.ANONYMOUS)
                    .build();
        }

        return toMinimalUserDetails(viewerContext);

    }

    public static final UserProjection EMPTY = new UserProjection(
            null, null, null, null, null, null, null, null
    );

    private boolean isSelf(ViewerContext viewerContext){
        if(viewerContext == null || viewerContext.getUserId() == null || keycloak_id == null){
            return false;
        }

        return viewerContext.getUserId().equals(keycloak_id.toString());
    }

    private boolean canViewAnonymous(ViewerContext viewerContext){
        if (viewerContext == null) return  false;
        return isSelf(viewerContext) || viewerContext.isModeratorOrAdmin();
    }


    @Override
    public String getFirstName() {
        return first_name;
    }

    @Override
    public String getLastName() {
        return last_name;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public String getDisplayName() {
        return display_name;
    }
}
