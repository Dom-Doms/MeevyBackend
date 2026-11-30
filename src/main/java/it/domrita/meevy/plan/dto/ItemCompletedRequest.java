package it.domrita.meevy.plan.dto;

import jakarta.validation.constraints.NotNull;

public record ItemCompletedRequest(

        @NotNull
        Boolean completed

) {
}