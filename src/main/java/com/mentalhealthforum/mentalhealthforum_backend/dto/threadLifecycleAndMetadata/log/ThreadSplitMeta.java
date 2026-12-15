package com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.log;

import java.util.UUID;

public record ThreadSplitMeta(
        UUID newThreadId,
        String newThreadTitle,
        int movedPostCount
) {}
