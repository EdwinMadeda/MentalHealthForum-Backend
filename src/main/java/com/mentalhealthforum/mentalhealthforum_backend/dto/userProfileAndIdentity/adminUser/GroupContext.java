package com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import lombok.Getter;

/**
 * Operation contexts for group dropdowns.
 * Each context represents a specific operation with its own set of allowed groups.
 *
 * <p>The enum constant name is the wire identifier used in query parameters
 * (e.g. {@code ?groupContext=SYNCED}). {@link #getDisplayName()} is the
 * user-facing label. {@link #getDescription()} is the explanatory text.
 */
@Getter
public enum GroupContext {
    CREATE("Create", "Create a new user and assign their initial group"),
    REISSUE("Reissue", "Reissue an existing invitation for a pending user"),
    PENDING("Pending", "Update a pending user's group or status in the lobby"),
    SYNCED("Synced", "Update a fully onboarded user's group or status"),
    REVOKE("Revoke", "Cancel an invitation for a pending user"); // terminal — no group re-assignment

    private final String displayName;
    private final String description;

    GroupContext(String displayName, String description) {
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
