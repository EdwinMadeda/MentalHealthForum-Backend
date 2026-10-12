package com.mentalhealthforum.mentalhealthforum_backend.dto.discovery;

import com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.ThreadProjection;

import java.time.Instant;
import java.util.UUID;

public record BookmarkedThreadRecord(
    // Bookmark fields
    UUID bookmark_id,
    String bookmark_notes,
    Instant bookmarked_at,

    // Thread fields (what ThreadProjection needs)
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
    public ThreadProjection toThreadProjection() {
        return new ThreadProjection(
                thread_id,
                title,
                thread_type,
                thread_status,
                post_count,
                view_count,
                last_activity_at,
                content_warning_type,
                is_sticky,
                is_featured,
                is_deleted,
                category_id,
                creator_id,
                can_view
        );
    }

}
