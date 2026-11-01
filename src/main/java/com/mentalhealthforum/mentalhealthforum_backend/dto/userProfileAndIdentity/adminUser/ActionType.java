package com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import lombok.Getter;

@Getter
public enum ActionType {
    PROMOTE("Promote", "Moving up the hierarchy to a higher privilege level"),
    DEMOTE("Demote", "Moving down the hierarchy to a lower privilege level"),
    CORRECT("Correct", "Fixing an improper or out-of-policy group assignment"),
    SAME("No Change", "Current active group with no modifications made");

    private final String displayName;
    private final String description;

    ActionType(String displayName, String description) {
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

}
