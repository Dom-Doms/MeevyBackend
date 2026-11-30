package it.domrita.meevy.admin.dto;

import it.domrita.meevy.user.role.AccountStatus;
import jakarta.validation.constraints.NotNull;

// Richiesta di modifica dello stato di un account.
public record UpdateAccountStatusRequest(
        @NotNull AccountStatus status
) {
}