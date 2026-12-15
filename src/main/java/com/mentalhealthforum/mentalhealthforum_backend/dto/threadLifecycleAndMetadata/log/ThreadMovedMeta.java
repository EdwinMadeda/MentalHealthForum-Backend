package com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.log;

import java.util.UUID;

public record ThreadMovedMeta(
        UUID fromCategoryId,
        UUID toCategoryId
) {}
