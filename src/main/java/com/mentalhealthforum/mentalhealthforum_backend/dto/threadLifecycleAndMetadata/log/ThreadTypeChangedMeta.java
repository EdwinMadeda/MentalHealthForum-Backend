package com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.log;

import com.mentalhealthforum.mentalhealthforum_backend.enums.ThreadType;

public record ThreadTypeChangedMeta(
        ThreadType previousThreadType,
        ThreadType newThreadType,
        boolean clearedResolution
) {
}
