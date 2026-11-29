package it.domrita.meevy.flashcard.dto;
import java.time.Instant;

public record FlashcardEditorResponse(

        Long userId,
        String firstName,
        String lastName,
        Instant grantedAt

) {
}