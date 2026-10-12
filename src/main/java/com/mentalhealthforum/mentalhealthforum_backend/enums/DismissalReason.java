package com.mentalhealthforum.mentalhealthforum_backend.enums;

public enum DismissalReason {
    FALSE_POSITIVE,
    NO_VIOLATION,
    ALREADY_HANDLED,
    CONTENT_GONE,
    INSUFFICIENT_EVIDENCE,
    USER_EDUCATED,
    DUPLICATE_REPORT,
    ALLOWED_CONTENT,
    PROTECTED_CONTENT;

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
