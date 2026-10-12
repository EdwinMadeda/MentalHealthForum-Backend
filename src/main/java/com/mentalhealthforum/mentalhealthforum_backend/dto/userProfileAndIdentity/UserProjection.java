package com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity;

import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserDetails;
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

    public UserDetails toUserDetails() {

        if(!Boolean.TRUE.equals(is_visible)){
            return toRestrictedUserDetails();
        }

        return UserDetails.builder()
                .userId(keycloak_id)
                .displayName(getPublicIdentifier())
                .avatarUrl(avatar_url)
                .initials(getInitials())
                .lastActiveAt(last_active_at)
                .isVisible(is_visible)
                .build();
    }

    public UserDetails toMinimalUserDetails() {
        if(!Boolean.TRUE.equals(is_visible)){
            return toRestrictedUserDetails();
        }

        return UserDetails.builder()
                .userId(keycloak_id)
                .displayName(getPublicIdentifier())
                .avatarUrl(avatar_url)
                .initials(getInitials())
                .isVisible(is_visible)
                .build();
    }

    private UserDetails toRestrictedUserDetails() {
        return UserDetails.builder()
                .userId(keycloak_id)
                .displayName(getPublicIdentifier())
                .initials(getInitials())
                .isVisible(is_visible)
                .build();
    }

    public UserDetails toAnonymousUserDetails(Boolean isAnonymous, String anonymousIdentifier){

        if(Boolean.TRUE.equals(isAnonymous)){
            return UserDetails.builder()
                    .userId(keycloak_id)
                    .displayName(anonymousIdentifier)
                    .initials(AnonymousNameGenerator.deriveAnonymousInitials(anonymousIdentifier))
                    .isVisible(is_visible)
                    .build();
        }

        return toUserDetails();

    }

    public UserDetails toAnonymousMinimalUserDetails(Boolean isAnonymous, String anonymousIdentifier){

        if(Boolean.TRUE.equals(isAnonymous)){
            return UserDetails.builder()
                    .userId(keycloak_id)
                    .displayName(anonymousIdentifier)
                    .initials(AnonymousNameGenerator.deriveAnonymousInitials(anonymousIdentifier))
                    .isVisible(is_visible)
                    .build();
        }

        return toMinimalUserDetails();

    }

    public static final UserProjection EMPTY = new UserProjection(
            null, null, null, null, null, null, null, null
    );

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
