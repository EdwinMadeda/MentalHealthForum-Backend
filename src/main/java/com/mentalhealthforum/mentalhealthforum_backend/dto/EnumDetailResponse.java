package com.mentalhealthforum.mentalhealthforum_backend.dto;

import lombok.Getter;
import lombok.experimental.SuperBuilder;

@Getter
@SuperBuilder
public class EnumDetailResponse {
    private String name;        // e.g., "AWAITING_VERIFICATION"
    private String displayName; // e.g., "Awaiting Verification"
    private String description; // e.g., "User account has been created..."
}
