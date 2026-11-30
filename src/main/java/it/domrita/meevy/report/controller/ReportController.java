package it.domrita.meevy.report.controller;

import it.domrita.meevy.report.dto.*;
import it.domrita.meevy.report.role.ReportStatus;
import it.domrita.meevy.report.service.ReportService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    // Crea una segnalazione.
    @PostMapping("/reports")
    public ResponseEntity<ReportResponse> createReport(
            @Valid @RequestBody CreateReportRequest request
    ) {

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(reportService.createReport(request));
    }

    // Recupera le segnalazioni inviate dall'utente.
    @GetMapping("/reports/mine")
    public ResponseEntity<ReportPageResponse> getMyReports(
            @RequestParam(required = false) ReportStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {

        return ResponseEntity.ok(
                reportService.getMyReports(status, page, size)
        );
    }

    // Coda di moderazione di un gruppo.
    @GetMapping("/groups/{groupId}/reports")
    public ResponseEntity<ReportPageResponse> getGroupReports(
            @PathVariable Long groupId,
            @RequestParam(required = false) ReportStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {

        return ResponseEntity.ok(
                reportService.getGroupReports(
                        groupId,
                        status,
                        page,
                        size
                )
        );
    }

    // Coda delle segnalazioni amministrative.
    @GetMapping("/admin/reports")
    public ResponseEntity<ReportPageResponse> getAdminReports(
            @RequestParam(required = false) ReportStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {

        return ResponseEntity.ok(
                reportService.getAdminReports(
                        status,
                        page,
                        size
                )
        );
    }

    // Dettaglio della segnalazione.
    @GetMapping("/reports/{reportId}")
    public ResponseEntity<ReportResponse> getReport(
            @PathVariable Long reportId
    ) {

        return ResponseEntity.ok(
                reportService.getReport(reportId)
        );
    }

    // Storico degli interventi di moderazione.
    @GetMapping("/reports/{reportId}/history")
    public ResponseEntity<List<ReportHistoryResponse>> getHistory(
            @PathVariable Long reportId
    ) {

        return ResponseEntity.ok(
                reportService.getHistory(reportId)
        );
    }

    // Presa in carico.
    @PostMapping("/reports/{reportId}/take")
    public ResponseEntity<ReportResponse> takeInCharge(
            @PathVariable Long reportId
    ) {

        return ResponseEntity.ok(
                reportService.takeInCharge(reportId)
        );
    }

    // Inoltro all'amministrazione.
    @PostMapping("/reports/{reportId}/escalate")
    public ResponseEntity<ReportResponse> escalate(
            @PathVariable Long reportId,
            @Valid @RequestBody ReportNoteRequest request
    ) {

        return ResponseEntity.ok(
                reportService.escalate(reportId, request)
        );
    }

    // Risoluzione, eventualmente con espulsione.
    @PostMapping("/reports/{reportId}/resolve")
    public ResponseEntity<ReportResponse> resolve(
            @PathVariable Long reportId,
            @Valid @RequestBody ResolveReportRequest request
    ) {

        return ResponseEntity.ok(
                reportService.resolve(reportId, request)
        );
    }

    // Rifiuto della segnalazione.
    @PostMapping("/reports/{reportId}/reject")
    public ResponseEntity<ReportResponse> reject(
            @PathVariable Long reportId,
            @Valid @RequestBody ReportNoteRequest request
    ) {

        return ResponseEntity.ok(
                reportService.reject(reportId, request)
        );
    }
}