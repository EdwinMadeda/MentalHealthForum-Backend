package com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity;

import java.util.UUID;

public record ProfileVisibilityRecord(UUID user_id, boolean visible) {}
