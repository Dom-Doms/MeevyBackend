package it.domrita.meevy.plan.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record ItemRequest(

        @NotBlank
        @Size(max = 1000)
        String text,

        LocalDate dueDate

) {
}