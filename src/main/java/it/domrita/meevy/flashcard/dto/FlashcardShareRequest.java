package it.domrita.meevy.flashcard.dto;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

public record FlashcardShareRequest(

        //Flashcard che vogliamo condividere
        @NotEmpty
        List<@NotNull @Positive Long> flashcardIds,

        //Gruppi con cui vogliamo condividere le flashcard
        @NotEmpty
        List<@NotNull @Positive Long> groupIds

) {
}