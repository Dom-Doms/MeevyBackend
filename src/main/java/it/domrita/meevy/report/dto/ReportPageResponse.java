package it.domrita.meevy.report.dto;

import java.util.List;

public record ReportPageResponse(
        List<ReportResponse> reports,
        long totalElements,
        int totalPages,
        int page,
        int size
) {
}