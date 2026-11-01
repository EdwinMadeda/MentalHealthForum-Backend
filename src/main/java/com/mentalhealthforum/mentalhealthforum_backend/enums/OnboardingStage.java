package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser.GroupContext;
import lombok.Getter;

@Getter
public enum OnboardingStage {
    AWAITING_VERIFICATION(
            "Awaiting Verification",
            "User account has been created via invitation, but email address verification is still pending."
    ),
    AWAITING_PASSWORD_RESET(
            "Awaiting Password Reset",
            "User is required to set a new password before gaining full access to the platform."
    ),
    AWAITING_PROFILE_COMPLETION(
            "Awaiting Profile Completion",
            "Email is verified and password is set; the user must now complete their mandatory profile details."
    );

    private final String displayName; // Human-readable name
    private final String description;

    OnboardingStage(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    // Reusable self-mapping method
    public EnumDetailResponse toDetail() {
        return EnumDetailResponse.builder()
                .name(this.name())
                .displayName(this.displayName)
                .description(this.description)
                .build();
    }

    /**
     * Returns the {@link GroupContext} that governs which operations are
     * available at this onboarding stage.
     *
     * <p>Stage-to-context mapping:
     * <ul>
     *   <li>{@link #AWAITING_VERIFICATION} → {@link GroupContext#REISSUE}:
     *       the user hasn't verified their email, so the only applicable
     *       operations are reissue and revoke. Group changes and status changes
     *       are blocked by {@code updatePendingAdminInvite}.</li>
     *   <li>{@link #AWAITING_PASSWORD_RESET}, {@link #AWAITING_PROFILE_COMPLETION}
     *       → {@link GroupContext#PENDING}: the user has verified their email,
     *       so full pending-user management applies (group changes, status
     *       changes, reissue, revoke).</li>
     * </ul>
     *
     * <p>This method is the authoritative mapping between lifecycle stage and
     * operation context for callers that need to know what context applies to
     * this stage.
     */
    public GroupContext toGroupContext() {
        return switch (this){
            case AWAITING_VERIFICATION -> GroupContext.REISSUE;
            case AWAITING_PASSWORD_RESET, AWAITING_PROFILE_COMPLETION -> GroupContext.PENDING;
        };
    }


}
