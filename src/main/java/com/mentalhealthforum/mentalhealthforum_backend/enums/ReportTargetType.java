package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import lombok.Getter;

@Getter
public enum ReportTargetType {
    THREAD("Thread", "A discussion thread or main topic post."),
    POST("Post", "An individual reply or contribution within a thread."),
    USER("User", "A community member's profile or account activity.");

    private final String displayName;
    private final String description;

    ReportTargetType(String displayName, String description) {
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

    public static ReportTargetType fromString(String value){
        if(value == null){
            return null;
        }
        try {
            return ReportTargetType.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
