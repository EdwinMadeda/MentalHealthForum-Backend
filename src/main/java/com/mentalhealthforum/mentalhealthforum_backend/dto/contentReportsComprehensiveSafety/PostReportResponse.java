package com.mentalhealthforum.mentalhealthforum_backend.dto.contentReportsComprehensiveSafety;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.PostDetails;
import com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.ThreadDetails;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserDetails;
import com.mentalhealthforum.mentalhealthforum_backend.enums.*;
import lombok.Builder;
import lombok.Data;
import java.time.Instant;
import java.util.UUID;

@Data
@Builder
public class PostReportResponse implements ReportResponse {
    // Common report fields
    private UUID id;
    private EnumDetailResponse targetType;
    private EnumDetailResponse reportCategory;
    private EnumDetailResponse severity;
    private String reason;
    private String details;
    private EnumDetailResponse status;
    private String resolutionNotes;
    private EnumDetailResponse actionTaken;
    private String actionTakenDetails;
    private EnumDetailResponse dismissalReason;
    private Instant reportedAt;
    private Instant lastModifiedAt;
    private Boolean isAnonymous;

    // Reporter info
    private UserDetails reporter;

    // Post-specific fields (REQUIRED)
    private PostDetails post;

    // Thread context (optional - may be null if thread deleted)
    private ThreadDetails thread;

    // Reported user (the post author) - REQUIRED
    private UserDetails reportedUser;

    // Moderation info
    private UserDetails assignedModerator;
    private UserDetails reviewer;

    private Instant assignedAt;
    private Instant reviewedAt;

}