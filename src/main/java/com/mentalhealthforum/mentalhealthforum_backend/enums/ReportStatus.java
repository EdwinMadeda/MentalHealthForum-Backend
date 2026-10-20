package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import lombok.Getter;

@Getter
public enum ReportStatus {
    PENDING(
            "Pending",
            "Awaiting review by the moderation team."
    ),
    UNDER_REVIEW(
            "Under Review",
            "Currently being evaluated by a moderator."
    ),
    ACTION_TAKEN(
            "Action Taken",
            "Appropriate action was taken to address the report."
    ),
    DISMISSED(
            "Dismissed",
            "Reviewed and concluded with no further action required."
    ),
    ESCALATED(
            "Escalated",
            "Referred to administrators for specialized review."
    );

    private final String displayName;
    private final String description;

    ReportStatus(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    // Reusable self-mapping method for uniform DTO responses & settings forms
    public EnumDetailResponse toDetail(){
        return EnumDetailResponse.builder()
                .name(this.name())
                .displayName(this.displayName)
                .description(this.description)
                .build();
    }

    public static ReportStatus fromString(String value){
        if(value == null){
            return null;
        }
        try {
            return ReportStatus.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
