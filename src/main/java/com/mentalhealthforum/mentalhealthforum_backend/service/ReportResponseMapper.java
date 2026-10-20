package com.mentalhealthforum.mentalhealthforum_backend.service;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.contentReportsComprehensiveSafety.PostReportResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.contentReportsComprehensiveSafety.ReportResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.contentReportsComprehensiveSafety.ThreadReportResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.contentReportsComprehensiveSafety.UserReportResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.postsRicherContentAndSafety.PostDetails;
import com.mentalhealthforum.mentalhealthforum_backend.dto.threadLifecycleAndMetadata.ThreadDetails;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserDetails;
import com.mentalhealthforum.mentalhealthforum_backend.model.ContentReportEntity;
import org.springframework.stereotype.Component;

@Component
public class ReportResponseMapper {

    public ThreadReportResponse toThreadReportResponse(
            ContentReportEntity report,
            UserDetails reporter,
            ThreadDetails thread,
            UserDetails assignedModerator,
            UserDetails reviewer
    ) {

            ReportMetadata metadata = ReportMetadata.from(report);

            return ThreadReportResponse.builder()
                    .id(report.getId())
                    .targetType(metadata.targetType)
                    .reportCategory(metadata.reportCategory)
                    .severity(metadata.severity)
                    .reason(report.getReason())
                    .details(report.getDetails())
                    .status(metadata.reportStatus)
                    .resolutionNotes(report.getResolutionNotes())
                    .actionTaken(metadata.actionTaken)
                    .actionTakenDetails(report.getActionTakenDetails())
                    .dismissalReason(metadata.dismissalReason)
                    .reportedAt(report.getReportedAt())
                    .lastModifiedAt(report.getLastModifiedAt())
                    .isAnonymous(report.getIsAnonymous())
                    .reporter(reporter)
                    .thread(thread)
                    .assignedModerator(assignedModerator)
                    .reviewer(reviewer)
                    .assignedAt(report.getAssignedAt())
                    .reviewedAt(report.getReviewedAt())
                    .build();
    }

    public PostReportResponse toPostReportResponse(
            ContentReportEntity report,
            UserDetails reporter,
            UserDetails reportedUser,
            ThreadDetails thread,
            UserDetails assignedModerator,
            UserDetails reviewer,
            Boolean canView

    ) {
            ReportMetadata metadata = ReportMetadata.from(report);

            String postContent = canView ? report.getPostContent() : "[Content Unavailable]";

            PostDetails post = PostDetails.builder()
                    .id(report.getPostId())
                    .content(postContent)
                    .canView(canView)
                    .build();

            return PostReportResponse.builder()
                    .id(report.getId())
                    .targetType(metadata.targetType)
                    .reportCategory(metadata.reportCategory)
                    .severity(metadata.severity)
                    .reason(report.getReason())
                    .details(report.getDetails())
                    .status(metadata.reportStatus)
                    .resolutionNotes(report.getResolutionNotes())
                    .actionTaken(metadata.actionTaken)
                    .actionTakenDetails(report.getActionTakenDetails())
                    .dismissalReason(metadata.dismissalReason)
                    .reportedAt(report.getReportedAt())
                    .lastModifiedAt(report.getLastModifiedAt())
                    .isAnonymous(report.getIsAnonymous())
                    .reporter(reporter)
                    .post(post)
                    .thread(thread)
                    .reportedUser(reportedUser)
                    .assignedModerator(assignedModerator)
                    .reviewer(reviewer)
                    .assignedAt(report.getAssignedAt())
                    .reviewedAt(report.getReviewedAt())
                    .build();
    }

    public UserReportResponse toUserReportResponse(
            ContentReportEntity report,
            UserDetails reporter,
            UserDetails reportedUser,
            UserDetails assignedModerator,
            UserDetails reviewer
    ){

        ReportMetadata metadata = ReportMetadata.from(report);

        return UserReportResponse.builder()
                .id(report.getId())
                .targetType(metadata.targetType)
                .reportCategory(metadata.reportCategory)
                .severity(metadata.severity)
                .reason(report.getReason())
                .details(report.getDetails())
                .status(metadata.reportStatus)
                .resolutionNotes(report.getResolutionNotes())
                .actionTaken(metadata.actionTaken)
                .actionTakenDetails(report.getActionTakenDetails())
                .dismissalReason(metadata.dismissalReason)
                .reportedAt(report.getReportedAt())
                .lastModifiedAt(report.getLastModifiedAt())
                .isAnonymous(report.getIsAnonymous())
                .reporter(reporter)
                .reportedUser(reportedUser)
                .assignedModerator(assignedModerator)
                .reviewer(reviewer)
                .assignedAt(report.getAssignedAt())
                .reviewedAt(report.getReviewedAt())
                .build();
    }

    public ReportResponse toResponse(
            ContentReportEntity report,
            UserDetails reporterDetails,
            UserDetails reportedUserDetails,
            ThreadDetails threadDetails,
            UserDetails assignedModeratorDetails,
            UserDetails reviewerDetails,
            Boolean canView
    ){


        UserDetails effectiveReporter = Boolean.TRUE.equals(report.getIsAnonymous())
                ? null
                : reporterDetails;

        return switch (report.getTargetType()){

            case THREAD -> toThreadReportResponse(report, effectiveReporter, threadDetails, assignedModeratorDetails, reviewerDetails);

            case POST -> toPostReportResponse(report, effectiveReporter, reportedUserDetails, threadDetails, assignedModeratorDetails, reviewerDetails, canView);

            case USER -> toUserReportResponse(report, effectiveReporter, reportedUserDetails, assignedModeratorDetails, reviewerDetails);

        };
    }

    private record ReportMetadata(
        EnumDetailResponse targetType,
        EnumDetailResponse reportCategory,
        EnumDetailResponse severity,
        EnumDetailResponse reportStatus,
        EnumDetailResponse actionTaken,
        EnumDetailResponse dismissalReason
    ){
        static ReportMetadata from(ContentReportEntity report){
            return new ReportMetadata(
                    report.getTargetType().toDetail(),
                    report.getReportCategory().toDetail(),
                    report.getSeverity().toDetail(),
                    report.getStatus().toDetail(),
                    report.getActionTaken() != null ? report.getActionTaken().toDetail() : null,
                    report.getDismissalReason() != null ?  report.getDismissalReason().toDetail() : null
            );
        }
    }

}
