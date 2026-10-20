package com.mentalhealthforum.mentalhealthforum_backend.dto.contentReportsComprehensiveSafety;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.enums.Severity;

import lombok.Getter;
import lombok.experimental.SuperBuilder;

@Getter
@SuperBuilder
public class ReportCategoryDetailResponse extends EnumDetailResponse {
    private final boolean requiresDetails;
    private final Severity defaultSeverity;
    private final String detailPrompt;
}
