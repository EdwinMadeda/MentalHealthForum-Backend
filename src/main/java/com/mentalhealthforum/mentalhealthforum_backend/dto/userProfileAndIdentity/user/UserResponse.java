package com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.timezone.TimezoneDetails;
import com.mentalhealthforum.mentalhealthforum_backend.enums.AccountStatus;
import com.mentalhealthforum.mentalhealthforum_backend.enums.GroupPath;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ProfileVisibility;
import com.mentalhealthforum.mentalhealthforum_backend.enums.RealmRole;
import lombok.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The official DTO returned to clients for displaying user profile information.
 * Now includes comprehensive profile data for rich user interfaces.
 */
@Setter
@Getter
public class UserResponse {

    // -- Core Identity ---
    private UUID userId; // The Keycloak ID
    private String email;
    private String username;
    private String firstName;
    private String lastName;
    private String bio;
    private Instant dateJoined;
    private boolean isSelf;

    // -- Transit Informative Data --
    private String pendingEmail;
    private String initials;
    private Boolean isOnboarding;

    // --- Enhanced Profile Data ---
    private String displayName;
    private String avatarUrl;
    private String timezone;  // Just the ID (e.g., "Mexico/BajaSur")
    private TimezoneDetails timezoneDetails;  // Full details (displayName, offset, region)
    private String language;
    private EnumDetailResponse profileVisibility;

    // --- Engagement Metrics ---
    private Integer postsCount;
    private Double reputationScore;
    private Instant lastActiveAt;
    private Instant lastPostedAt;
    private Instant lastLoginAt;
    private EnumDetailResponse accountStatus;
    private Boolean isActive;
    private Boolean isEnabled;

    // --- Cached Keycloak Data (UI Context) ---
    private List<EnumDetailResponse> roles;
    private List<EnumDetailResponse> groups;

    private Boolean isConnected;

    // --- User Preferences ---
    // private NotificationPreferences notificationPreferences;

    // PROFILE CONSTRUCTOR (Privacy-Respecting) ===
    public UserResponse(
            UUID userId,
            Instant dateJoined,
            boolean isSelf,
            String displayName,
            Integer postsCount,
            Double reputationScore,
            Instant lastActiveAt,
            Instant lastPostedAt,
            Boolean isActive,
            List<EnumDetailResponse> roles,
            List<EnumDetailResponse> groups
            ) {
        this.userId = userId;
        this.dateJoined = dateJoined;
        this.isSelf = isSelf;
        this.displayName = displayName;
        this.postsCount = postsCount;
        this.reputationScore = reputationScore;
        this.lastActiveAt = lastActiveAt;
        this.lastPostedAt = lastPostedAt;
        this.isActive = isActive;
        this.roles = roles;
        this.groups = groups;

        // NO NULL SETTING HERE - fields remain uninitialized (null by default)
        // Privacy enforcement happens in the mapper, not here
    }

}
