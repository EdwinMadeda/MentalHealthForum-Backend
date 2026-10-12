package com.mentalhealthforum.mentalhealthforum_backend.controller.moderator;

import com.mentalhealthforum.mentalhealthforum_backend.dto.PaginatedResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.StandardSuccessResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.ViewerContext;
import com.mentalhealthforum.mentalhealthforum_backend.dto.contentReportsComprehensiveSafety.*;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ReportCategory;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ReportStatus;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ReportTargetType;
import com.mentalhealthforum.mentalhealthforum_backend.enums.Severity;
import com.mentalhealthforum.mentalhealthforum_backend.enums.listings.ReportSortField;
import com.mentalhealthforum.mentalhealthforum_backend.service.JwtClaimsExtractor;
import com.mentalhealthforum.mentalhealthforum_backend.service.ContentReportService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("api/moderator/forum/content-reports")
public class ModeratorContentReportController {

    private final ContentReportService contentReportService;
    private final JwtClaimsExtractor jwtClaimsExtractor;

    public ModeratorContentReportController(
            ContentReportService contentReportService,
            JwtClaimsExtractor jwtClaimsExtractor) {
        this.contentReportService = contentReportService;
        this.jwtClaimsExtractor = jwtClaimsExtractor;
    }

    // ==================== REPORT MANAGEMENT ====================

    @GetMapping
    public Mono<ResponseEntity<StandardSuccessResponse<PaginatedResponse<ReportResponse>>>> getAllReports(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false, name = "reporter_id") UUID reporterId,
            @RequestParam(required = false, name = "reported_user_id") UUID reportedUserId,
            @RequestParam(required = false, name = "thread_id") UUID threadId,
            @RequestParam(required = false, name = "post_id") UUID postId,
            @RequestParam(required = false, name = "target_type") ReportTargetType targetType,
            @RequestParam(required = false) ReportStatus status,
            @RequestParam(required = false) ReportCategory category,
            @RequestParam(required = false) Severity severity,
            @RequestParam(required = false, name = "assigned_to") UUID assignedTo,
            @RequestParam(required = false, name = "reviewed_by") UUID reviewedBy,
            @RequestParam(required = false, name = "search")  String search,
            @RequestParam(defaultValue = "REPORTED_AT", name = "sort_by") ReportSortField sortBy,
            @RequestParam(required = false, name = "sort_direction") String sortDirection
    ){

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);
        return contentReportService.getAllReports(page, size, reporterId, reportedUserId, threadId, postId, targetType, status, category, severity, assignedTo, reviewedBy, search, sortBy, sortDirection, viewerContext)
                .map(reports->
                        ResponseEntity.ok(new StandardSuccessResponse<>("Content reports retrieved successfully", reports)));
    }

    @GetMapping("/{reportId}")
    public Mono<ResponseEntity<StandardSuccessResponse<ReportResponse>>> getReport(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID reportId
            ){

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);
        return contentReportService.getReportById(reportId, viewerContext)
                .map(report->
                        ResponseEntity.ok(new StandardSuccessResponse<>("Content report retrieved successfully", report)));
    }

    @PatchMapping("/{reportId}/assign")
    public Mono<ResponseEntity<StandardSuccessResponse<ReportResponse>>> assignReport(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID reportId,
            @RequestParam UUID moderatorId
    ){

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);
        return contentReportService.assignReport(reportId, moderatorId, viewerContext)
                .map(report->
                        ResponseEntity.ok(new StandardSuccessResponse<>("Content report assigned successfully", report)));
    }

    @PatchMapping("/{reportId}/resolve")
    public Mono<ResponseEntity<StandardSuccessResponse<ReportResponse>>> resolveReport(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID reportId,
            @Valid @RequestBody ResolveReportRequest request
            ){

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);
        return contentReportService.resolveReport(reportId, request, viewerContext)
                .map(report->
                        ResponseEntity.ok(new StandardSuccessResponse<>("Content report resolved successfully", report)));
    }

    @PatchMapping("/{reportId}/dismiss")
    public Mono<ResponseEntity<StandardSuccessResponse<ReportResponse>>> dismissReport(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID reportId,
            @Valid @RequestBody DismissReportRequest request
    ){

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);
        return contentReportService.dismissReport(reportId, request, viewerContext)
                .map(report->
                        ResponseEntity.ok(new StandardSuccessResponse<>("Content report dismissed successfully", report)));
    }

    @PatchMapping("/{reportId}/esclate")
    public Mono<ResponseEntity<StandardSuccessResponse<ReportResponse>>> escalateReport(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID reportId,
            @Valid @RequestBody EscalateReportRequest request
    ){

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);
        return contentReportService.escalateReport(reportId, request, viewerContext)
                .map(report->
                        ResponseEntity.ok(new StandardSuccessResponse<>("Content report escalated successfully", report)));
    }

    @PatchMapping("/{reportId}/details")
    public Mono<ResponseEntity<StandardSuccessResponse<ReportResponse>>> updatedReportDetails(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID reportId,
            @Valid @RequestBody UpdateReportDetailsRequest request
    ){

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);
        return contentReportService.updateReportDetails(reportId, request, viewerContext)
                .map(report->
                        ResponseEntity.ok(new StandardSuccessResponse<>("Content report details updated successfully", report)));
    }

    // ==================== USER REPORT HISTORY (Moderator View) ====================

    @GetMapping("/users/{userId}/history")
    public Mono<ResponseEntity<StandardSuccessResponse<UserReportHistoryResponse>>> getUserReportHistory(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId
    ){

        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);
        return contentReportService.getUserReportHistory(userId, viewerContext)
                .map(history ->
                        ResponseEntity.ok(new StandardSuccessResponse<>("Content user report history retrieved successfully", history)));
    }

    // ==================== REFERENCE DATA ====================

    @GetMapping("/templates/actions")
    public Mono<ResponseEntity<StandardSuccessResponse<List<ModerationActionTemplateResponse>>>> getModeratorActionTemplates(
            @AuthenticationPrincipal Jwt jwt
    ){
        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);

        return contentReportService.getModerationActionTemplates(viewerContext)
                .collectList()
                .map(templates ->
                        ResponseEntity.ok(new StandardSuccessResponse<>("Moderation action templates retrieved successfully", templates)));
    }

    @GetMapping("/templates/dismissal-reason")
    public Mono<ResponseEntity<StandardSuccessResponse<List<DismissalReasonTemplateResponse>>>> getDismissalReasonTemplates(
            @AuthenticationPrincipal Jwt jwt
    ){
        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);

        return contentReportService.getDismissalReasonTemplates(viewerContext)
                .collectList()
                .map(templates ->
                        ResponseEntity.ok(new StandardSuccessResponse<>("Dismissal reason templates retrieved successfully", templates)));
    }

}
