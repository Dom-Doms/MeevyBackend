package it.domrita.meevy.report.dto;

import it.domrita.meevy.report.role.*;

import java.time.Instant;

public record ReportResponse(
        Long id,
        Long reporterUserId,
        Long groupId,
        String groupName,
        ReportTargetType targetType,
        Long targetId,
        Long targetUserId,
        String targetSummary,
        String reason,
        ReportStatus status,
        ReportRoute route,
        ReportPriority priority,
        Long assignedToUserId,
        Instant createdAt,
        Instant updatedAt,
        Instant closedAt
) {
}