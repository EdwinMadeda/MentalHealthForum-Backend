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
                is_category_visible,

                creator_id,
                creator_first_name,
                creator_last_name,
                creator_username,
                creator_display_name,
                creator_avatar_url,
                creator_last_active_at,
                creator_is_visible
        );
    }

}
