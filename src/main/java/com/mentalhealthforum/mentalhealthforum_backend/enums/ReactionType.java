package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.ReactionTypeDetailResponse;
import lombok.Getter;

@Getter
public enum ReactionType {
    // TODO: Consider renaming UPVOTE to RESONATE / AGREE in a future migration
    UPVOTE(
            "Resonate",
            "This contribution resonates with me or aligns with my experience.",
            1
    ),
    HELPFUL(
            "Helpful",
            "Offers practical, constructive, or actionable perspective.",
            2
    ),
    SUPPORTIVE(
            "Supportive",
            "Offering care, presence, and emotional support.",
            3
    ),
    INSIGHTFUL(
            "Insightful",
            "Brings a thoughtful or fresh perspective to the conversation.",
            4
    ),
    HUGS(
            "Virtual Hug",
            "Sending warmth, comfort, and quiet encouragement.",
            5
    ),
    RELATABLE(
            "Relatable",
            "Thank you for sharing; I have felt or experienced something similar.",
            6
    ),
    BRAVE(
            "Brave",
            "Honoring the vulnerability and courage it took to share this.",
            7
    ),
    HOPE(
            "Hopeful",
            "Offers encouragement, optimism, or a sense of hope.",
            8
    );

    private final String displayName;
    private final String description;
    private final int sortOrder;

    ReactionType(String displayName, String description, int sortOrder) {
        this.displayName = displayName;
        this.description = description;
        this.sortOrder = sortOrder;
    }

    public EnumDetailResponse toDetail(){
        return EnumDetailResponse.builder()
                .name(this.name())
                .displayName(this.displayName)
                .description(this.description)
                .build();
    }

    public ReactionTypeDetailResponse toDetailedResponse() {
        return ReactionTypeDetailResponse.builder()
                .name(this.name())
                .displayName(this.displayName)
                .description(this.description)
                .sortOrder(this.sortOrder)
                .build();
    }

}
