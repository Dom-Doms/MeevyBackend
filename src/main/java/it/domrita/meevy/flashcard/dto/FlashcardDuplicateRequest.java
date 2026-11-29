package it.domrita.meevy.flashcard.dto;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record FlashcardDuplicateRequest(

        //Materia personale dove vogliamo copiare la flashcard
        @NotNull
        @Positive
        Long subjectId

) {
}