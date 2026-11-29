package it.domrita.meevy.admin.dto;

import java.util.List;

// Contiene gli utenti trovati e le informazioni di paginazione.
public record AdminUsersPageResponse(
        List<AdminUserResponse> users,
        long totalElements,
        int totalPages,
        int page,
        int size
) {
}