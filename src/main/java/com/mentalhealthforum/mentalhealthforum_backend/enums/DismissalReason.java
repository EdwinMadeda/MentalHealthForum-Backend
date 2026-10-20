package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.contentReportsComprehensiveSafety.DismissalReasonDetailResponse;
import lombok.Getter;

@Getter
public enum DismissalReason {

    FALSE_POSITIVE(
            "False Positive",
            "Reviewed and verified as consistent with community guidelines.",
            "After careful review, this content was found to align with our community guidelines."
    ),
    NO_VIOLATION(
            "No Violation Found",
            "The reported content does not breach community interaction norms.",
            "Our moderation team reviewed this report and confirmed the content respects community standards."
    ),
    ALREADY_HANDLED(
            "Already Addressed",
            "The reported concern has already been addressed by the team.",
            "Thank you for reaching out; this concern has already been addressed."
    ),
    CONTENT_GONE(
            "Content No Longer Available",
            "The reported content or account is no longer accessible.",
            "The reported item is no longer available on the platform."
    ),
    INSUFFICIENT_EVIDENCE(
            "Insufficient Context",
            "Not enough context available to make a clear determination.",
            "We couldn't verify a violation based on the details provided. Thank you for helping keep the space safe."
    ),
    // TODO: Rename enum constant USER_EDUCATED to GUIDANCE_PROVIDED in a future migration to align with non-prescriptive tone
    USER_EDUCATED(
            "Guidance Provided",
            "Informal guidance was privately offered to support community understanding.",
            "Private peer guidance was provided to support healthy interactions moving forward."
    ),
    DUPLICATE_REPORT(
            "Duplicate Report",
            "This concern was already logged in another report.",
            "This item was already flagged in another report currently under review."
    ),
    ALLOWED_CONTENT(
            "Permitted Expression",
            "Content falls within accepted personal expression guidelines.",
            "This contribution is permitted under our personal expression policies."
    ),
    PROTECTED_CONTENT(
            "Protected Safe Space Sharing",
            "Content represents valid personal sharing or lived experience.",
            "Sharing personal struggles or lived experiences in search of peer connection is welcomed and protected here."
    );

    private  final String displayName;
    private final String description;
    private final String defaultNotificationMessage;

    DismissalReason(String displayName, String description, String defaultNotificationMessage) {
        this.displayName = displayName;
        this.description = description;
        this.defaultNotificationMessage = defaultNotificationMessage;
    }

    public EnumDetailResponse toDetail(){
        return EnumDetailResponse.builder()
                .name(this.name())
                .displayName(this.displayName)
                .description(this.description)
                .build();
    }

    public DismissalReasonDetailResponse toDetailedResponse(){
        return DismissalReasonDetailResponse.builder()
                .name(this.name())
                .displayName(this.displayName)
                .description(this.getDescription())
                .defaultNotificationMessage(this.defaultNotificationMessage).build();
    }

    public static DismissalReason fromString(String value){
        if(value == null){
            return null;
        }
        try {
            return DismissalReason.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
