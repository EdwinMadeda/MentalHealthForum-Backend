package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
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
}
