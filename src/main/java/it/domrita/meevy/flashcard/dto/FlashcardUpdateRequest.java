package it.domrita.meevy.flashcard.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;

public record FlashcardUpdateRequest(

        @NotBlank
        String question,

        @NotBlank
        String answer,

        @PositiveOrZero
        Long version,

        String token

) {
}