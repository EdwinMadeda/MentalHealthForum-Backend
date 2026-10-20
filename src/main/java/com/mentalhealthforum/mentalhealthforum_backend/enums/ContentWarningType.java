package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import lombok.Getter;

@Getter
public enum ContentWarningType {
      NONE(
              "None",
              "No content warnings applied."
      ),
      SELF_HARM(
              "Self-Harm Concerns",
              "Contains reflections or discussions surrounding self-harm."
      ),
      SUICIDE(
              "Crisis & Distress",
              "Contains sensitive themes surrounding acute distress or suicidal thoughts."
      ),
      TRAUMA(
              "Traumatic Experiences",
              "Discusses distressing or traumatic events."
      ),
      ABUSE(
              "Abuse & Interpersonal Harm",
              "Mentions experiences of emotional, physical, or psychological harm."
      ),
      VIOLENCE(
              "Violence or Threats",
              "Contains depictions or discussions of violence."
      ),
      SUBSTANCE_USE(
              "Substance Use",
              "Discusses substance use, addiction, or recovery experiences."
      ),
      EATING_DISORDERS(
              "Eating & Body Image Concerns",
              "Discusses struggles surrounding body image or eating behaviors."
      );

      private final String displayName;
      private final String description;

    ContentWarningType(String displayName, String description) {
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

    public static ContentWarningType fromString(String value){
            if(value == null){
                  return null;
            }
            try {
                  return ContentWarningType.valueOf(value.toUpperCase());
            } catch (IllegalArgumentException e) {
                  return null;
            }
      }
}
