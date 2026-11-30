package it.domrita.meevy.admin.dto;

import it.domrita.meevy.user.role.AccountStatus;
import java.time.Instant;

// Informazioni dell'utente visibili all'amministratore.
public record AdminUserResponse(
        Long id,
        String email,
        String firstName,
        String lastName,
        AccountStatus accountStatus,
        Instant createdAt
) {
}