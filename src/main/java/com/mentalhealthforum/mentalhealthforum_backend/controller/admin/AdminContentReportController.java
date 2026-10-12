package com.mentalhealthforum.mentalhealthforum_backend.controller.admin;

import com.mentalhealthforum.mentalhealthforum_backend.service.JwtClaimsExtractor;
import com.mentalhealthforum.mentalhealthforum_backend.service.ContentReportService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("api/moderator/forum/content-reports")
public class AdminContentReportController {

    private final ContentReportService contentReportService;
    private final JwtClaimsExtractor jwtClaimsExtractor;

    public AdminContentReportController(
            ContentReportService contentReportService,
            JwtClaimsExtractor jwtClaimsExtractor) {
        this.contentReportService = contentReportService;
        this.jwtClaimsExtractor = jwtClaimsExtractor;
    }

    // TODO: Future - Admin ban functionality
    // POST /api/admin/reports/users/{userId}/ban - Ban user from submitting reports
    // DELETE /api/admin/reports/users/{userId}/ban - Remove ban
    // GET /api/admin/reports/users/{userId}/ban-status - Check ban status

}
