package com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserDetails;
import com.mentalhealthforum.mentalhealthforum_backend.enums.GroupPath;
import com.mentalhealthforum.mentalhealthforum_backend.enums.OnboardingStage;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Response DTO for pending admin invitations.
 */
@Data
@Builder
public class PendingAdminInviteResponse {
    // Primary key used by the application
    private UUID userId;

    // Basic Profile Information
    private String username;
    private String firstName;
    private String lastName;
    private String email;

    // Rich group details including paths and descriptions
    private List<EnumDetailResponse> groups;

    // Status and Audit Fields
    private boolean isEnabled;
    private boolean isEmailVerified;

    // Invited by Details (single object)
    private UserDetails invitedBy;

    private Instant dateCreated;
    private Instant updatedAt;

    // Rich onboarding stage details including tooltips
    private EnumDetailResponse currentStage;

    // Raw stage enum for backend logic (context derivation, etc.)
    // Hidden from the wire — the frontend uses currentStage (EnumDetailResponse).
    @JsonIgnore
    private OnboardingStage currentStageEnum;

    // Expiry fields
    private Instant expiresAt;
    private boolean isExpired;
    private boolean isEligibleForPurge;

};