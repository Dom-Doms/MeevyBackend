package it.domrita.meevy.report.controller;

import it.domrita.meevy.report.dto.*;
import it.domrita.meevy.report.role.*;
import it.domrita.meevy.report.service.ReportService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class ReportControllerTest {

    @Mock
    private ReportService service;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new ReportController(service))
                .build();
    }

    private ReportResponse response(ReportStatus status) {
        return new ReportResponse(
                90L, 1L, 10L, "Java",
                ReportTargetType.USER, 2L, 2L,
                "Utente #2", "Insulti",
                status, ReportRoute.GROUP, ReportPriority.NORMAL,
                null, null, null, null
        );
    }

    @Test
    void creates() throws Exception {
        when(service.createReport(any(CreateReportRequest.class)))
                .thenReturn(response(ReportStatus.OPEN));

        mockMvc.perform(post("/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetType": "USER",
                                  "groupId": 10,
                                  "targetId": 2,
                                  "reason": "Insulti"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(90))
                .andExpect(jsonPath("$.status").value("OPEN"));

        verify(service).createReport(
                new CreateReportRequest(
                        ReportTargetType.USER, 10L, 2L, "Insulti"
                )
        );
    }

    @Test
    void listsGroup() throws Exception {
        when(service.getGroupReports(
                10L, ReportStatus.OPEN, 0, 10
        )).thenReturn(new ReportPageResponse(
                List.of(response(ReportStatus.OPEN)),
                1L, 1, 0, 10
        ));

        mockMvc.perform(get("/groups/10/reports")
                        .param("status", "OPEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reports[0].id").value(90))
                .andExpect(jsonPath("$.totalElements").value(1));

        verify(service).getGroupReports(
                10L, ReportStatus.OPEN, 0, 10
        );
    }

    @Test
    void takes() throws Exception {
        when(service.takeInCharge(90L))
                .thenReturn(response(ReportStatus.IN_PROGRESS));

        mockMvc.perform(post("/reports/90/take"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        verify(service).takeInCharge(90L);
    }

    @Test
    void resolves() throws Exception {
        when(service.resolve(
                eq(90L), any(ResolveReportRequest.class)
        )).thenReturn(response(ReportStatus.RESOLVED));

        mockMvc.perform(post("/reports/90/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "action": "NONE",
                                  "note": "Problema chiarito"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));

        verify(service).resolve(
                90L,
                new ResolveReportRequest(
                        ReportResolutionAction.NONE,
                        "Problema chiarito"
                )
        );
    }

    @Test
    void rejectsBadType() throws Exception {
        mockMvc.perform(post("/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetType": "INVALID",
                                  "reason": "Motivo"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }
}