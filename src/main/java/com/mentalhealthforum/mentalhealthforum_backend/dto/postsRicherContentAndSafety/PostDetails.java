package com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety;

import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserDetails;
import com.mentalhealthforum.mentalhealthforum_backend.enums.PostType;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
public class PostDetails {
    private UUID id;
    private String content;
    private PostType postType;
    private UserDetails author;
    private Boolean isDeleted;
    private Boolean isAnonymous;
    private Instant createdAt;
    private Boolean canView;

    public static PostDetails defaultPost() {
        return PostDetails.builder()
                .id(null)
                .content(null)
                .postType(null)
                .author(null)
                .isDeleted(null)
                .isAnonymous(null)
                .createdAt(null)
                .canView(null)
                .build();
    }
}
