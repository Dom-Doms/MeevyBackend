package it.domrita.meevy.flashcard.controller;

import it.domrita.meevy.flashcard.dto.FlashcardShareRequest;
import it.domrita.meevy.flashcard.dto.FlashcardShareResponse;
import it.domrita.meevy.flashcard.exception.FlashcardNotFoundException;
import it.domrita.meevy.flashcard.service.FlashcardShareService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;


@RestController
@RequestMapping("/flashcards")
@RequiredArgsConstructor
public class FlashcardShareController {

    private final FlashcardShareService shareService;


    //Condividiamo una o più flashcard con i gruppi scelti
    @PostMapping("/shares")
    public ResponseEntity<List<FlashcardShareResponse>> share(
            @Valid @RequestBody FlashcardShareRequest request
    ) {

        List<FlashcardShareResponse> shares = shareService.share(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(shares);
    }


    //Recuperiamo le condivisioni di una flashcard personale
    @GetMapping("/{cardId}/shares")
    public ResponseEntity<List<FlashcardShareResponse>> getShares(
            @PathVariable Long cardId
    ) {

        List<FlashcardShareResponse> shares = shareService.getShares(cardId);

        return ResponseEntity.status(HttpStatus.OK).body(shares);
    }


    //Eliminiamo una condivisione senza cancellare la flashcard
    @DeleteMapping("/{cardId}/shares/{groupId}")
    public ResponseEntity<Void> removeShare(
            @PathVariable Long cardId,
            @PathVariable Long groupId
    ) {

        shareService.removeShare(cardId, groupId);

        return ResponseEntity.noContent().build();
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