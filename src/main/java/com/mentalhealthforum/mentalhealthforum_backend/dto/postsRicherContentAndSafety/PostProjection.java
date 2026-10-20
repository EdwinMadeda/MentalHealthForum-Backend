package com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety;

import com.mentalhealthforum.mentalhealthforum_backend.dto.ViewerContext;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.UserProjection;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserDetails;
import com.mentalhealthforum.mentalhealthforum_backend.enums.PostType;

import java.time.Instant;
import java.util.UUID;

public record PostProjection(
        // Post fields
        UUID post_id,
        String content,
        String post_type,
        Boolean is_deleted,
        Boolean is_anonymous,
        String anonymous_identifier,
        Instant created_at,
        Boolean is_category_visible,

        // Author fields
        UUID author_id,
        String author_first_name,
        String author_last_name,
        String author_username,
        String author_display_name,
        String author_avatar_url,
        Instant author_last_active_at,
        Boolean author_is_visible

) {

    public PostDetails toPostDetails(ViewerContext viewerContext){
        if(!Boolean.TRUE.equals(is_category_visible)){
            return toRestrictedPostDetails();
        }

        return PostDetails.builder()
                .id(post_id)
                .content(content)
                .postType(PostType.fromString(post_type))
                .author(authorDetails(viewerContext))
                .isDeleted(is_deleted)
                .isAnonymous(is_anonymous)
                .createdAt(created_at)
                .canView(true)
                .build();
    }

    public PostDetails toMinimalPostDetails(){
        if(!Boolean.TRUE.equals(is_category_visible)){
            return toRestrictedPostDetails();
        }

        return PostDetails.builder()
                .id(post_id)
                .content(content)
                .postType(PostType.fromString(post_type))
                .createdAt(created_at)
                .canView(true)
                .build();
    }

    public static final PostProjection EMPTY = new PostProjection(
            null, null, null,
            null,
            null, null,
            null,
            null,
            null, null, null, null, null, null,
            null, null
    );

    private PostDetails toRestrictedPostDetails() {
        return PostDetails.builder()
                .id(post_id)
                .content("[Content Unavailable]")
                .canView(false)
                .build();
    }

    private UserDetails authorDetails(ViewerContext viewerContext) {
        return  new UserProjection(
                author_id,
                author_first_name,
                author_last_name,
                author_username,
                author_display_name,
                author_avatar_url,
                author_last_active_at,
                author_is_visible
        ).toAnonymousUserDetails(is_anonymous, anonymous_identifier, viewerContext);
    }

}
