package com.mentalhealthforum.mentalhealthforum_backend.dto.contentReportsComprehensiveSafety;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserDetails;
import com.mentalhealthforum.mentalhealthforum_backend.enums.*;
import java.time.Instant;
import java.util.UUID;

public interface ReportResponse {
    UUID getId();
    EnumDetailResponse getTargetType();
    EnumDetailResponse getReportCategory();
    EnumDetailResponse getSeverity();
    EnumDetailResponse getStatus();
    String getReason();
    String getDetails();
    String getResolutionNotes();
    EnumDetailResponse getActionTaken();
    String getActionTakenDetails();
    EnumDetailResponse getDismissalReason();

    Instant getLastModifiedAt();
    Boolean getIsAnonymous();

    // Reporter info
    UserDetails getReporter();
    Instant getReportedAt();

    // Moderation info
    UserDetails getAssignedModerator();
    UserDetails getReviewer();

    Instant getAssignedAt();
    Instant getReviewedAt();

}