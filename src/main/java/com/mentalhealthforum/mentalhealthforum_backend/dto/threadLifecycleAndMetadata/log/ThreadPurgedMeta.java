package com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.log;

import java.time.Instant;

public record ThreadPurgedMeta(
        String title,
        Instant threadCreatedAt
) {}
