package it.domrita.meevy.plan.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PlanRequest(

        @NotBlank
        @Size(max = 150)
        String title

) {
}