package com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.ViewerContext;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.UserProjection;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserDetails;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ContentWarningType;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ThreadStatus;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ThreadType;

import java.time.Instant;
import java.util.UUID;

public record ThreadProjection(
        UUID thread_id,
        String title,
        String thread_type,
        String thread_status,

        Integer post_count,
        Integer view_count,
        Instant last_activity_at,

        String content_warning_type,
        Boolean is_sticky,
        Boolean is_featured,
        Boolean is_deleted,

        UUID category_id,
        Boolean is_category_visible,

        // Creator fields
        UUID creator_id,
        String creator_first_name,
        String creator_last_name,
        String creator_username,
        String creator_display_name,
        String creator_avatar_url,
        Instant creator_last_active_at,
        Boolean creator_is_visible

) {

    public ThreadDetails toThreadDetails(ViewerContext viewerContext){

        if(!Boolean.TRUE.equals(is_category_visible)){
            return toRestrictedThreadDetails();
        }

        return ThreadDetails.builder()
                .id(thread_id)
                .title(title)
                .creator(creatorDetails(viewerContext))
                .threadType(threadTypeDetail())
                .threadStatus(threadStatusDetail())
                .postCount(post_count)
                .viewCount(view_count)
                .lastActivityAt(last_activity_at)
                .contentWarningType(contentWarningTypeDetail())
                .isSticky(is_sticky)
                .isFeatured(is_featured)
                .isOpen(computeIsOpen())
                .canView(is_category_visible)
                .build();
    }

    public ThreadDetails toMinimalThreadDetails(ViewerContext viewerContext){

        if(!Boolean.TRUE.equals(is_category_visible)){
            return toRestrictedThreadDetails();
        }

        return ThreadDetails.builder()
                .id(thread_id)
                .title(title)
                .creator(creatorDetails(viewerContext))
                .threadType(threadTypeDetail())
                .threadStatus(threadStatusDetail())
                .lastActivityAt(last_activity_at)
                .canView(is_category_visible)
                .build();
    }

    public static final ThreadProjection EMPTY = new ThreadProjection(
            null, null, null, null,
            null, null, null, null,
            null, null, null,
            null,
            null, null, null, null,
            null, null, null, null,
            null
    );

    public ThreadDetails toRestrictedThreadDetails(){
        return ThreadDetails.builder()
                .id(thread_id)
                .title("[Content Unavailable]")
                .canView(false)
                .build();
    }

    public boolean computeIsOpen(){return ThreadStatus.fromString(thread_status) == ThreadStatus.OPEN && !is_deleted;}

    private UserDetails creatorDetails(ViewerContext viewerContext){
        return  new UserProjection(
                creator_id,
                creator_first_name,
                creator_last_name,
                creator_username,
                creator_display_name,
                creator_avatar_url,
                creator_last_active_at,
                creator_is_visible
        ).toUserDetails(viewerContext);
    }

    private EnumDetailResponse threadTypeDetail(){

        ThreadType threadTypeEnum = ThreadType.fromString(this.thread_type);

        return threadTypeEnum != null ? threadTypeEnum.toDetail() : null;

    }

    private EnumDetailResponse threadStatusDetail(){

        ThreadStatus threadStatusEnum = ThreadStatus.fromString(this.thread_status);

        return threadStatusEnum != null ? threadStatusEnum.toDetail() : null;

    }

    private EnumDetailResponse contentWarningTypeDetail(){

        ContentWarningType contentWarningTypeEnum = ContentWarningType.fromString(this.content_warning_type);

        return contentWarningTypeEnum != null ? contentWarningTypeEnum.toDetail() : null;

    }

}
