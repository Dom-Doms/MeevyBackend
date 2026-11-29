package it.domrita.meevy.flashcard.dto;
import java.time.Instant;


public record LeaseTokenResponse(

        String token,
        Instant expiresAt

) {
}