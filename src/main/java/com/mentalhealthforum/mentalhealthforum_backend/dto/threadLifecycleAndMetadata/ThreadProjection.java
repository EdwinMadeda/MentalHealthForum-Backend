package com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata;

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
        UUID creator_id,

        Boolean can_view
) {

    public ThreadDetails toThreadDetails(){

        if(!Boolean.TRUE.equals(can_view)){
            return toRestrictedThreadDetails();
        }

        return ThreadDetails.builder()
                .id(thread_id)
                .title(title)
                .threadType(ThreadType.fromString(thread_type))
                .threadStatus(ThreadStatus.fromString(thread_status))
                .postCount(post_count)
                .viewCount(view_count)
                .lastActivityAt(last_activity_at)
                .contentWarningType(ContentWarningType.fromString(content_warning_type))
                .isSticky(is_sticky)
                .isFeatured(is_featured)
                .isOpen(computeIsOpen())
                .canView(can_view)
                .build();
    }

    public ThreadDetails toMinimalThreadDetails(){

        if(!Boolean.TRUE.equals(can_view)){
            return toRestrictedThreadDetails();
        }

        return ThreadDetails.builder()
                .id(thread_id)
                .title(title)
                .threadType(ThreadType.fromString(thread_type))
                .threadStatus(ThreadStatus.fromString(thread_status))
                .lastActivityAt(last_activity_at)
                .canView(can_view)
                .build();
    }

    public static final ThreadProjection EMPTY = new ThreadProjection(
            null, null, null, null,
            null, null, null, null,
            null, null, null,
            null, null,
            null
    );

    private ThreadDetails toRestrictedThreadDetails(){
        return ThreadDetails.builder()
                .id(thread_id)
                .title("[Content Unavailable]")
                .canView(false)
                .build();
    }

    public boolean computeIsOpen(){return ThreadStatus.fromString(thread_status) == ThreadStatus.OPEN && !is_deleted;}
}
