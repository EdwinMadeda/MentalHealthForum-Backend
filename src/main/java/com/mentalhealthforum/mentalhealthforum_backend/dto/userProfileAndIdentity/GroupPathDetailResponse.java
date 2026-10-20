package com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import lombok.Getter;
import lombok.experimental.SuperBuilder;

@Getter
@SuperBuilder
public class GroupPathDetailResponse extends EnumDetailResponse {
    private final String path;
}
