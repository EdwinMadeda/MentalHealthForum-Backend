package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import lombok.Getter;

/**
 * Represents the lifecycle and governance state of a member account.

 * Business & Persistence Invariants:
 * - ACTIVE: Default state upon successful email/account verification.
 * - BANNED: Admin-enforced terminal restriction. Prevents authentication and invalidates active session tokens.
 * - PENDING_DELETION: Triggers a scheduled background task for grace-period expiration before transition to PURGED.
 * - PURGED: Irreversible state where PII is scrubbed. Content retains foreign key reference to "Deleted User" system entity.
 */
@Getter
public enum AccountStatus {

    ACTIVE(
            "Active",
             "Account is active with standard platform access and participation privileges."
    ),
    BANNED(
            "Restricted",
            "Account access is restricted indefinitely due to safety or community policy violations."
    ),
    PENDING_DELETION(
            "Pending Deletion",
             "Account deletion requested. Access is paused during the standard retention grace period."
    ),
    PURGED(
            "Deactivated",
              "Account personal data has been removed. Public contributions are anonymized."
    );

    private final String displayName;
    private final String description;


    AccountStatus(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }


    public EnumDetailResponse toDetail(){
        return EnumDetailResponse.builder()
                .name(this.name())
                .displayName(this.displayName)
                .description(this.description)
                .build();
    }

}
