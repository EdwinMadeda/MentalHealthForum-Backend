package com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.log;

import com.mentalhealthforum.mentalhealthforum_backend.enums.ContentWarningType;

public record ThreadContentWarningMeta(
        ContentWarningType contentWarningType,
        String contentWarningCustomText
) {}
