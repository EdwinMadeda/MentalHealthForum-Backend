package com.mentalhealthforum.mentalhealthforum_backend.service;

public interface UserDisplayComputable {
    String getFirstName();
    String getLastName();
    String getUsername();
    String getDisplayName();

    default String getInitials(){

        String firstName = getFirstName();
        String lastName = getLastName();
        String username = getUsername();

        if (firstName != null && lastName != null &&
                !firstName.isBlank() && !lastName.isBlank()) {
            return (firstName.charAt(0) + "" + lastName.charAt(0)).toUpperCase();
        }

        if (username != null && !username.isBlank()) {
            return String.valueOf(username.charAt(0)).toUpperCase();
        }

        return "??";
    }

    // Returns a privacy-respecting display identifier.
    default String getPublicIdentifier() {
        String displayName = getDisplayName();

        // Prefer user-chosen display name
        if(displayName != null && !displayName.isBlank()){
            return displayName;
        }

        // Fallback to initials
        return this.getInitials();
    }


}
