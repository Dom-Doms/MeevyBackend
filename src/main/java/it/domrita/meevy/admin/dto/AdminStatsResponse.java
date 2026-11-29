package it.domrita.meevy.admin.dto;

// Statistiche generali degli utenti della piattaforma.
public record AdminStatsResponse(
        long registeredUsers,
        long activeUsers,
        long bannedUsers,
        long suspendedUsers
) {
}