package it.domrita.meevy.report.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReportNoteRequest(
        @NotBlank @Size(max = 500) String note
) {
}