package it.domrita.meevy.admin.controller;

import it.domrita.meevy.admin.dto.AdminStatsResponse;
import it.domrita.meevy.admin.dto.AdminUserResponse;
import it.domrita.meevy.admin.dto.AdminUsersPageResponse;
import it.domrita.meevy.admin.service.AdminService;
import it.domrita.meevy.user.role.AccountStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class AdminControllerTest {

    @Mock
    private AdminService adminService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        // Test del mapping HTTP senza avviare Spring o PostgreSQL.
        mockMvc = MockMvcBuilders
                .standaloneSetup(new AdminController(adminService))
                .build();
    }

    @Test
    void ricercaRestituisceJsonEPaginazione() throws Exception {
        AdminUserResponse user = new AdminUserResponse(
                42L, "rita@example.com", "Rita", "Rossi",
                AccountStatus.ACTIVE, Instant.parse("2026-11-01T10:00:00Z")
        );
        when(adminService.searchUsers("rita", 1, 5)).thenReturn(
                new AdminUsersPageResponse(List.of(user), 6L, 2, 1, 5)
        );

        mockMvc.perform(get("/admin/users")
                        .param("q", "rita")
                        .param("page", "1")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.users[0].id").value(42))
                .andExpect(jsonPath("$.users[0].email").value("rita@example.com"))
                .andExpect(jsonPath("$.users[0].accountStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.users[0].passwordHash").doesNotExist());

        verify(adminService).searchUsers("rita", 1, 5);
    }

    @Test
    void ricercaUsaValoriPredefiniti() throws Exception {
        when(adminService.searchUsers("", 0, 10)).thenReturn(
                new AdminUsersPageResponse(List.of(), 0L, 0, 0, 10)
        );

        mockMvc.perform(get("/admin/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.users").isEmpty());

        verify(adminService).searchUsers("", 0, 10);
    }

    @Test
    void dashboardRestituisceStatistiche() throws Exception {
        when(adminService.getStats()).thenReturn(
                new AdminStatsResponse(20L, 15L, 3L, 2L)
        );

        mockMvc.perform(get("/admin/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registeredUsers").value(20))
                .andExpect(jsonPath("$.activeUsers").value(15))
                .andExpect(jsonPath("$.bannedUsers").value(3))
                .andExpect(jsonPath("$.suspendedUsers").value(2));

        verify(adminService).getStats();
    }

    @Test
    void patchBanInvocaServiceERestituisceStato() throws Exception {
        when(adminService.updateUserStatus(42L, AccountStatus.BANNED)).thenReturn(
                new AdminUserResponse(
                        42L, "rita@example.com", "Rita", "Rossi",
                        AccountStatus.BANNED, Instant.parse("2026-11-01T10:00:00Z")
                )
        );

        mockMvc.perform(patch("/admin/users/42/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"BANNED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.accountStatus").value("BANNED"));

        verify(adminService).updateUserStatus(42L, AccountStatus.BANNED);
    }

    @Test
    void patchUnbanInvocaService() throws Exception {
        when(adminService.updateUserStatus(42L, AccountStatus.ACTIVE)).thenReturn(
                new AdminUserResponse(
                        42L, "rita@example.com", "Rita", "Rossi",
                        AccountStatus.ACTIVE, Instant.parse("2026-11-01T10:00:00Z")
                )
        );

        mockMvc.perform(patch("/admin/users/42/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("ACTIVE"));

        verify(adminService).updateUserStatus(42L, AccountStatus.ACTIVE);
    }

    @Test
    void patchStatoNonConsentitoPropaga400() throws Exception {
        when(adminService.updateUserStatus(42L, AccountStatus.SUSPENDED))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Stato non consentito."
                ));

        mockMvc.perform(patch("/admin/users/42/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void patchStatoSconosciutoRestituisce400() throws Exception {
        mockMvc.perform(patch("/admin/users/42/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"UNKNOWN\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(adminService);
    }
}
