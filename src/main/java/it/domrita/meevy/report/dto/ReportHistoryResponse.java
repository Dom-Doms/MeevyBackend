package it.domrita.meevy.report.dto;

import it.domrita.meevy.report.role.ReportHistoryAction;
import it.domrita.meevy.report.role.ReportStatus;

import java.time.Instant;

public record ReportHistoryResponse(
        Long id,
        Long actorUserId,
        ReportHistoryAction action,
        ReportStatus previousStatus,
        ReportStatus newStatus,
        String note,
        Instant createdAt
) {
}