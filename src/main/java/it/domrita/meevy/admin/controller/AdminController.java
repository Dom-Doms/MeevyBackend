package it.domrita.meevy.admin.controller;

import it.domrita.meevy.admin.dto.AdminStatsResponse;
import it.domrita.meevy.admin.dto.AdminUsersPageResponse;
import it.domrita.meevy.admin.service.AdminService;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;

    // GET /admin/users
    // Restituisce gli utenti registrati con ricerca e paginazione.
    @GetMapping("/users")
    public ResponseEntity<AdminUsersPageResponse> searchUsers(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {

        return ResponseEntity.ok(
                adminService.searchUsers(q, page, size)
        );
    }

    // GET /admin/stats
// Restituisce le statistiche generali della piattaforma.
    @GetMapping("/stats")
    public ResponseEntity<AdminStatsResponse> getStats() {

        return ResponseEntity.ok(
                adminService.getStats()
        );
    }
}