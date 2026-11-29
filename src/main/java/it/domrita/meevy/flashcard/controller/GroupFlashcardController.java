package it.domrita.meevy.flashcard.controller;

import it.domrita.meevy.flashcard.dto.FlashcardDuplicateRequest;
import it.domrita.meevy.flashcard.dto.FlashcardResponse;
import it.domrita.meevy.flashcard.dto.FlashcardUpdateRequest;
import it.domrita.meevy.flashcard.dto.GroupFlashcardResponse;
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
@RequestMapping("/groups/{groupId}/flashcards")
@RequiredArgsConstructor
public class GroupFlashcardController {

    private final FlashcardShareService shareService;


    //Recuperiamo tutte le flashcard condivise con il gruppo
    @GetMapping
    public ResponseEntity<List<GroupFlashcardResponse>> getFlashcards(
            @PathVariable Long groupId
    ) {

        List<GroupFlashcardResponse> cards = shareService.getGroupFlashcards(groupId);

        return ResponseEntity.status(HttpStatus.OK).body(cards);
    }


    //Recuperiamo una singola flashcard del gruppo
    @GetMapping("/{cardId}")
    public ResponseEntity<GroupFlashcardResponse> getFlashcard(
            @PathVariable Long groupId,
            @PathVariable Long cardId
    ) {

        GroupFlashcardResponse card = shareService.getGroupFlashcard(
                groupId,
                cardId
        );

        return ResponseEntity.status(HttpStatus.OK).body(card);
    }


    //Modifichiamo una flashcard se abbiamo il permesso Editor
    @PutMapping("/{cardId}")
    public ResponseEntity<GroupFlashcardResponse> updateFlashcard(
            @PathVariable Long groupId,
            @PathVariable Long cardId,
            @Valid @RequestBody FlashcardUpdateRequest request
    ) {

        GroupFlashcardResponse card = shareService.updateGroupFlashcard(
                groupId,
                cardId,
                request
        );

        return ResponseEntity.status(HttpStatus.OK).body(card);
    }


    //Copiamo la flashcard del gruppo in una materia personale
    @PostMapping("/{cardId}/duplicate")
    public ResponseEntity<FlashcardResponse> duplicateFlashcard(
            @PathVariable Long groupId,
            @PathVariable Long cardId,
            @Valid @RequestBody FlashcardDuplicateRequest request
    ) {

        FlashcardResponse card = shareService.duplicate(
                groupId,
                cardId,
                request
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(card);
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