package com.mentalhealthforum.mentalhealthforum_backend.enums;

public enum ProfileAccess {
    FULL,          // all extended fields
    RESTRICTED,    // name + initials only (visibility-limited)
    ANONYMOUS,     // anonymous identifier, no identity
}
