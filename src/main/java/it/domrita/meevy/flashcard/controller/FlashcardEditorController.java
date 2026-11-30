package it.domrita.meevy.flashcard.controller;
import it.domrita.meevy.flashcard.dto.FlashcardEditorResponse;
import it.domrita.meevy.flashcard.exception.FlashcardNotFoundException;
import it.domrita.meevy.flashcard.service.FlashcardEditorService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;


@RestController
@RequestMapping("/flashcards/{cardId}/shares/{groupId}/editors")
@RequiredArgsConstructor
public class FlashcardEditorController {

    private final FlashcardEditorService editorService;


    //Recuperiamo i membri che hanno il permesso Editor
    @GetMapping
    public ResponseEntity<List<FlashcardEditorResponse>> getEditors(
            @PathVariable Long cardId,
            @PathVariable Long groupId
    ) {

        List<FlashcardEditorResponse> editors = editorService.getEditors(
                cardId,
                groupId
        );

        return ResponseEntity.status(HttpStatus.OK).body(editors);
    }


    //Assegniamo il permesso Editor a un membro del gruppo
    @PostMapping("/{userId}")
    public ResponseEntity<Void> grantEditor(
            @PathVariable Long cardId,
            @PathVariable Long groupId,
            @PathVariable Long userId
    ) {

        editorService.grantEditor(cardId, groupId, userId);

        return ResponseEntity.status(HttpStatus.CREATED).build();
    }


    //Togliamo il permesso Editor a un membro del gruppo
    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> revokeEditor(
            @PathVariable Long cardId,
            @PathVariable Long groupId,
            @PathVariable Long userId
    ) {

        editorService.revokeEditor(cardId, groupId, userId);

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