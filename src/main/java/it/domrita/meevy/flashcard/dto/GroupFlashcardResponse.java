package it.domrita.meevy.flashcard.dto;
import java.time.Instant;


public record GroupFlashcardResponse(

        Long flashcardId,
        Long ownerId,
        String question,
        String answer,
        Long version,
        boolean owner,
        boolean canEdit,
        Instant updatedAt

) {
}