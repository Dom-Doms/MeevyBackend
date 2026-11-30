package it.domrita.meevy.report.dto;

import it.domrita.meevy.report.role.ReportResolutionAction;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ResolveReportRequest(
        @NotNull ReportResolutionAction action,
        @NotBlank @Size(max = 500) String note
) {
}