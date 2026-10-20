package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.contentReportsComprehensiveSafety.ReportCategoryDetailResponse;
import lombok.Getter;

@Getter
public enum ReportCategory  {
    SPAM(
            "Spam or Promotional",
            "Unsolicited promotions, repetitive posts, or off-topic automated content.",
            false,
            Severity.LOW,
            null
    ),
    HARASSMENT(
            "Harassment or Bullying",
            "Targeting, hostile behavior, or personal attacks toward another member.",
            true,
            Severity.HIGH,
            "If you feel comfortable, please mention specific details or context that concerned you."
    ),
    SELF_HARM(
            "Self-Harm Concerns",
            "Content indicating someone may be struggling with or engaging in self-harm.",
            true,
            Severity.CRITICAL,
            "Please describe what concerns you so our support team can reach out safely."
    ),
    SUICIDE(
            "Immediate Crisis or Distress",
            "Content expressing acute distress or crisis where immediate support may be needed.",
            true,
            Severity.CRITICAL,
            "Is the member expressing immediate safety concerns or reaching out for emergency support?"
    ),
    VIOLENCE(
            "Violence or Threats",
            "Threats of physical harm or inciting violence against individuals or groups.",
            true,
            Severity.CRITICAL,
            "Please quote or describe the specific statement of concern."
    ),
    MISINFORMATION(
            "Unverified or Harmful Guidance",
            "Potentially unsafe medical or mental health advice presented as definitive fact.",
            true,
            Severity.HIGH,
            "Please briefly explain why this advice may pose a risk to community members."
    ),
    PRIVACY_VIOLATION(
            "Privacy Concern",
            "Sharing personal, private, or identifying information without consent.",
            true,
            Severity.HIGH,
            "What identifying information was shared without permission?"
    ),
    INAPPROPRIATE(
            "Inappropriate Content",
            "Content that breaches community guidelines or respectful interaction norms.",
            true,
            Severity.MEDIUM,
            "Please share why this content feels out of alignment with our community norms."
    ),
    OTHER(
            "Other Concern",
            "A concern not covered above that requires review by our moderation team.",
            true,
            Severity.MEDIUM,
            "Please share any details that can help our team understand the situation."
    );

    private final String displayName;
    private final String description;
    private final Boolean requiresDetails;
    private final Severity defaultSeverity;
    private final String detailPrompt;


    ReportCategory(String displayName, String description, Boolean requiresDetails, Severity defaultSeverity, String detailPrompt) {
        this.displayName = displayName;
        this.description = description;
        this.requiresDetails = requiresDetails;
        this.defaultSeverity = defaultSeverity;
        this.detailPrompt = detailPrompt;
    }

    public EnumDetailResponse toDetail(){
        return EnumDetailResponse.builder()
                .name(this.name())
                .displayName(this.displayName)
                .description(this.description)
                .build();
    }

    public ReportCategoryDetailResponse toDetailedResponse(){
        return ReportCategoryDetailResponse.builder()
                .name(this.name())
                .displayName(this.displayName)
                .description(this.description)
                .requiresDetails(this.requiresDetails)
                .defaultSeverity(this.defaultSeverity)
                .detailPrompt(this.detailPrompt)
               .build();
    }

    public static ReportCategory fromString(String value){
        if(value == null){
            return null;
        }
        try {
            return ReportCategory.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
