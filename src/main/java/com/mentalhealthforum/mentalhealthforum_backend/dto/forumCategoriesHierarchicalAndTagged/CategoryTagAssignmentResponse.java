package com.mentalhealthforum.mentalhealthforum_backend.dto.forumCategoriesHierarchicalAndTagged;

import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserDetails;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
public class CategoryTagAssignmentResponse {

    private CategoryDetails category;
    private CategoryTagDetails tag;

    private UserDetails assignedBy;
    private Instant assignedAt;

}
