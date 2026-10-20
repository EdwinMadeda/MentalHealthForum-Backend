package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import lombok.Getter;

@Getter
public enum EditReason {
     // TODO: When building full moderation edit workflows, ensure revision history
     // preserves member agency and transparent audit trails without causing public shame.

     TYPO_FIX(
             "Spelling & Grammar",
             "Corrected minor typos or spelling mistakes."
     ),
     ADDED_CONTEXT(
             "Added Context",
             "Expanded upon thoughts or added relevant additional information."
     ),
     CONTENT_WARNING_ADDED(
             "Content Warning Added",
             "Added a content warning to help members navigate the topic safely."
     ),
     CLARIFICATION(
             "Clarification",
             "Rephrased content to make personal meaning or intentions clearer."
     ),
     REMOVED_PERSONAL_INFO(
             "Privacy Protection",
             "Removed identifying or private details to protect community privacy."
     ),
     CONTENT_POLICY_VIOLATION(
             "Community Guideline Alignment",
             "Adjusted content to align with community safety expectations."
     ),
     FORMATTING(
             "Formatting Improvement",
             "Adjusted layout, spacing, or text formatting for readability."
     ),
     OTHER(
             "Other Adjustment",
             "Updated content for reasons noted in edit details."
     );

     private final String displayName;
     private final String description;

    EditReason(String displayName, String description) {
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

}
