package com.mentalhealthforum.mentalhealthforum_backend.dto.contentReportsComprehensiveSafety;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.ThreadDetails;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserDetails;
import com.mentalhealthforum.mentalhealthforum_backend.enums.*;
import lombok.Builder;
import lombok.Data;
import java.time.Instant;
import java.util.UUID;

@Data
@Builder
public class ThreadReportResponse implements ReportResponse {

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

    // Thread-specific fields (REQUIRED)
    private ThreadDetails thread;

    // Moderation info
    private UserDetails assignedModerator;
    private UserDetails reviewer;

    private Instant assignedAt;
    private Instant reviewedAt;


}