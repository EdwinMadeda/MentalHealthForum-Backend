package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import lombok.Getter;

@Getter
public enum ThreadStatus {
    OPEN(
            "Open",
            "An active thread welcoming ongoing discussion and engagement."
    ),
    RESOLVED(
            "Resolved",
            "The thread owner's question or reflection has reached a meaningful conclusion."
    ),
    CLOSED(
            "Closed",
            "This conversation is completed and no longer accepting new posts, but remains visible for reading."
    ),
    ARCHIVED(
            "Archived",
            "Older community threads kept accessible for search and reference."
    );

    private final String displayName;
    private final String description;

    ThreadStatus(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    public EnumDetailResponse toDetail() {
        return EnumDetailResponse.builder()
                .name(this.name())
                .displayName(this.displayName)
                .description(this.description)
                .build();
    }

    public static ThreadStatus fromString(String value){
        if(value == null){
            return null;
        }
        try {
            return ThreadStatus.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
