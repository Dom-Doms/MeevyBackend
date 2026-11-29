package it.domrita.meevy.flashcard.dto;
import java.time.Instant;

public record FlashcardLeaseResponse(

        Long flashcardId,
        Long editorUserId,
        boolean active,
        Instant acquiredAt,
        Instant expiresAt

) {
}