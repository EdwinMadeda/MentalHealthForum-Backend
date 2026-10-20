package com.mentalhealthforum.mentalhealthforum_backend.enums;

import lombok.Getter;

/**
 * TODO: Evaluate merging ReportReasonCode directly into ReportCategory during the planned migration sweep.
 * Currently retained to preserve granular reporting insights and template definitions from legacy schema.
 */
@Getter
public enum ReportReasonCode {
    SPAM_PROMOTIONAL(
            "Promotional or Unsolicited Content",
            "Commercial advertising, links, or repetitive promotional messages.",
            ReportCategory.SPAM,
            null
    ),
    SPAM_OFFTOPIC(
            "Off-Topic Disruption",
            "Repeated off-topic or automated posts disrupting active discussion.",
            ReportCategory.SPAM,
            null
    ),
    HARASSMENT_BULLYING(
            "Hostile or Bullying Behavior",
            "Targeted hostility, intimidation, or persistent unwelcome interactions.",
            ReportCategory.HARASSMENT,
            "If safe to do so, please share brief context regarding these interactions."
    ),
    HARASSMENT_PERSONAL_ATTACK(
            "Personal Attack or Insult",
            "Direct insults, derogatory statements, or hostile comments aimed at a member.",
            ReportCategory.HARASSMENT,
            "Please specify which statement felt personally hostile."
    ),
    SELF_HARM_DETAILED(
            "Self-Harm Concerns",
            "Content describing or encouraging self-harm activities.",
            ReportCategory.SELF_HARM,
            "Our team will review this promptly to provide supportive outreach."
    ),
    SUICIDE_EXPRESSION(
            "Acute Crisis or Distress",
            "Expressions of severe emotional distress or suicidal thoughts.",
            ReportCategory.SUICIDE,
            "If you believe someone is in immediate physical danger, please note any critical details."
    ),
    VIOLENCE_THREATS(
            "Threats or Incitement",
            "Statements implying or threatening physical harm toward individuals or groups.",
            ReportCategory.VIOLENCE,
            "Please quote or describe the specific statement of concern."
    ),
    MISINFORMATION_DANGEROUS(
            "Unverified Risk or Advice",
            "Potentially unsafe medical or mental health guidance presented as factual advice.",
            ReportCategory.MISINFORMATION,
            "Briefly explain why this guidance may pose a physical or mental health risk."
    ),
    PRIVACY_DOXING(
            "Privacy or Personal Info Sharing",
            "Sharing private, identifying, or contact information without explicit permission.",
            ReportCategory.PRIVACY_VIOLATION,
            "What personal details were shared without consent?"
    ),
    INAPPROPRIATE_CONTENT(
            "Out of Alignment with Guidelines",
            "Contributions that breach community interaction norms or safe space expectations.",
            ReportCategory.INAPPROPRIATE,
            "Please briefly explain how this content feels out of alignment."
    ),
    OTHER_REASON(
            "Other Concern",
            "A concern not covered by the categories above requiring team review.",
            ReportCategory.OTHER,
            "Please share any details that help our team understand your concern."
    );

    private final String displayName;
    private final String description;
    private final ReportCategory reportCategory;
    private final String guidancePrompt;


    ReportReasonCode(String displayName, String description, ReportCategory reportCategory, String guidancePrompt) {
        this.displayName = displayName;
        this.description = description;
        this.reportCategory = reportCategory;
        this.guidancePrompt = guidancePrompt;
    }
}