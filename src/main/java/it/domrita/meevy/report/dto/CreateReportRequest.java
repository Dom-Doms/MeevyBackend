package it.domrita.meevy.report.dto;

import it.domrita.meevy.report.role.ReportTargetType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateReportRequest(
        @NotNull ReportTargetType targetType,
        @Positive Long groupId,
        @Positive Long targetId,
        @NotBlank @Size(max = 1500) String reason
) {
}