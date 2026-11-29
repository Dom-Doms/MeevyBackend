package it.domrita.meevy.flashcard.controller;
import it.domrita.meevy.flashcard.dto.FlashcardLeaseResponse;
import it.domrita.meevy.flashcard.dto.LeaseTokenResponse;
import it.domrita.meevy.flashcard.exception.FlashcardNotFoundException;
import it.domrita.meevy.flashcard.service.FlashcardEditLeaseService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;


@RestController
@RequiredArgsConstructor
public class FlashcardEditLeaseController {

    private final FlashcardEditLeaseService leaseService;

    //Il proprietario richiede una sessione di modifica
    @PostMapping("/flashcards/{cardId}/lease")
    public ResponseEntity<LeaseTokenResponse> acquireOwner(
            @PathVariable Long cardId
    ) {
        LeaseTokenResponse response = leaseService.acquireOwner(cardId);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    //Un membro richiede una sessione per una flashcard del gruppo
    @PostMapping("/groups/{groupId}/flashcards/{cardId}/lease")
    public ResponseEntity<LeaseTokenResponse> acquireGroup(
            @PathVariable Long groupId,
            @PathVariable Long cardId
    ) {
        LeaseTokenResponse response = leaseService.acquireGroup(
                groupId,
                cardId
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    //Rinnoviamo la sessione prima che scada
    @PostMapping("/flashcards/{cardId}/lease/renew")
    public ResponseEntity<LeaseTokenResponse> renew(
            @PathVariable Long cardId,
            @RequestHeader("X-Edit-Token") String token
    ) {
        LeaseTokenResponse response = leaseService.renew(cardId, token);

        return ResponseEntity.status(HttpStatus.OK).body(response);
    }


    //Liberiamo la flashcard quando termina la modifica
    @DeleteMapping("/flashcards/{cardId}/lease")
    public ResponseEntity<Void> release(
            @PathVariable Long cardId,
            @RequestHeader("X-Edit-Token") String token
    ) {
        leaseService.release(cardId, token);

        return ResponseEntity.noContent().build();
    }

    //Il proprietario controlla se la sua flashcard è occupata
    @GetMapping("/flashcards/{cardId}/lease")
    public ResponseEntity<FlashcardLeaseResponse> getOwnerStatus(
            @PathVariable Long cardId
    ) {

        FlashcardLeaseResponse response = leaseService.getOwnerStatus(cardId);

        return ResponseEntity.status(HttpStatus.OK).body(response);
    }

    //I membri controllano se una flashcard del gruppo è occupata
    @GetMapping("/groups/{groupId}/flashcards/{cardId}/lease")
    public ResponseEntity<FlashcardLeaseResponse> getGroupStatus(
            @PathVariable Long groupId,
            @PathVariable Long cardId
    ) {

        FlashcardLeaseResponse response = leaseService.getGroupStatus(
                groupId,
                cardId
        );

        return ResponseEntity.status(HttpStatus.OK).body(response);
    }

    //Restituiamo un errore se la flashcard non esiste
    @ExceptionHandler(FlashcardNotFoundException.class)
    public ProblemDetail handleFlashcardNotFound(
            FlashcardNotFoundException ex
    ) {

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.NOT_FOUND,
                ex.getMessage()
        );

        problem.setProperty("code", "FLASHCARD_NOT_FOUND");

        return problem;
    }
}