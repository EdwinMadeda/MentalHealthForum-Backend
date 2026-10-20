package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.ThreadTypeDetailResponse;
import lombok.Getter;

@Getter
public enum ThreadType {
    DISCUSSION(
            "Discussion",
            "An open-ended conversation to explore shared thoughts, ideas, or everyday topics.",
            "Sharing reflections, experiences, or thoughts on everyday life."
    ),
    QUESTION(
            "Question",
            "Inviting shared perspectives, insights, or experiences on a specific topic.",
            "Curious how others approach a specific situation or challenge."
    ),
    CRISIS_SUPPORT(
            "Crisis Support",
            "Connecting with the community for immediate support; alerts peer supporters and moderators.",
            "Reaching out for immediate peer connection and a supportive presence when things feel heavy."
    ),
    PEER_REVIEW(
            "Peer Review",
            "Sharing a personal reflection, piece of writing, or approach to gather thoughtful perspectives from peers.",
            "Sharing a personal piece or idea and welcoming gentle feedback."
    ),
    POLL(
            "Poll",
            "An interactive poll to gather collective perspectives and preferences from the community.",
            "Wondering how the community feels about a shared topic or idea."
    );

    private final String displayName;
    private final String description;
    private final String example;

    ThreadType(String displayName, String description, String example) {
        this.displayName = displayName;
        this.description = description;
        this.example = example;
    }

    public EnumDetailResponse toDetail() {
        return EnumDetailResponse.builder()
                .name(this.name())
                .displayName(this.displayName)
                .description(this.description)
                .build();
    }

    private ThreadTypeDetailResponse toDetailedResponse(){
        return ThreadTypeDetailResponse.builder()
                .name(this.name())
                .displayName(this.displayName)
                .description(this.description)
                .example(this.example)
                .build();
    }

    public static ThreadType fromString(String value){
        if(value == null){
            return null;
        }
        try {
            return ThreadType.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
