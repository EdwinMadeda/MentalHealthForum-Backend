package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import lombok.Getter;

@Getter
public enum Severity {
    LOW(
            "Low",
            "Minor issue with minimal community impact; queued for routine review."
    ),
    MEDIUM(
            "Medium",
            "Requires attention to maintain a safe and supportive space; standard priority."
    ),
    HIGH(
            "High",
            "Serious concern requiring prompt moderator attention."
    ),
    CRITICAL(
            "Critical",
            "Immediate danger or severe crisis requiring urgent review."
    );

    private final String displayName;
    private final String description;

    Severity(String displayName, String description) {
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

    public static Severity fromString(String value){
        if(value == null){
            return null;
        }
        try {
            return Severity.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
