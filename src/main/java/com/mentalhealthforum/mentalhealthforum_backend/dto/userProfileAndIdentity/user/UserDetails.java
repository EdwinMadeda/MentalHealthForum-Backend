package com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user;

import com.mentalhealthforum.mentalhealthforum_backend.enums.ProfileAccess;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
public class UserDetails {
    private UUID userId;
    private String displayName;
    private String avatarUrl;
    private String initials;
    private Instant lastActiveAt; // TODO: Implement activity tracking (sprint backlog)

    private boolean isSelf;
    private ProfileAccess profileAccess;

    // For unknown/default user
    public static UserDetails defaultUser(){
        return UserDetails.builder()
                .userId(null)
                .displayName(null)
                .avatarUrl(null)
                .initials(null)
                .lastActiveAt(null)
                .isSelf(false)
                .profileAccess(null)
                .build();
    }
}
