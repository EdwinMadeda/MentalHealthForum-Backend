package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import lombok.Getter;

/**
 * Governs evaluation rules for profile attribute projections and post-level ownership cards.

 * Access Evaluation Rules:
 * - MEMBERS_ONLY: Evaluated against SecurityContext authentication state.
 * - CONNECTED_ONLY: Requires an ACCEPTED row in the connections table between viewing user and profile owner.
 * - PRIVATE: Restricts response payload fields exclusively to self-query (isSelf = true) or admin authorization overrides.
 */
@Getter
public enum ProfileVisibility {

    MEMBERS_ONLY(
            "Community Members",
                    "Profile details are visible to authenticated community members."
    ),
    CONNECTED_ONLY(
            "Connections Only",
                    "Full profile details are restricted exclusively to established connections."
    ),
    PRIVATE(
            "Private",
                    "Only basic Profile details are available for public view."
    );

    private final String displayName;
    private final String description;

    ProfileVisibility(String displayName, String description) {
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
