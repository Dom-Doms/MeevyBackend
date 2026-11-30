package it.domrita.meevy.flashcard.dto;
import java.time.Instant;

public record FlashcardShareResponse(

        Long id,
        Long flashcardId,
        Long groupId,
        String groupName,
        Long sharedByUserId,
        Instant sharedAt

) {
}