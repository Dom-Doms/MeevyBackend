package it.domrita.meevy.flashcard.controller;

import it.domrita.meevy.common.exception.GlobalExceptionHandler;
import it.domrita.meevy.flashcard.dto.FlashcardDuplicateRequest;
import it.domrita.meevy.flashcard.dto.FlashcardResponse;
import it.domrita.meevy.flashcard.dto.FlashcardUpdateRequest;
import it.domrita.meevy.flashcard.dto.GroupFlashcardResponse;
import it.domrita.meevy.flashcard.exception.FlashcardNotFoundException;
import it.domrita.meevy.flashcard.service.FlashcardShareService;
import it.domrita.meevy.group.exception.GroupAccessDeniedException;
import it.domrita.meevy.subject.exception.SubjectNotFoundException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;


@ExtendWith(MockitoExtension.class)
public class GroupFlashcardControllerTest {

    @Mock
    private FlashcardShareService shareService;

    private MockMvc mockMvc;

    private static final Long GROUP_ID = 20L;
    private static final Long CARD_ID = 10L;
    private static final Long SUBJECT_ID = 5L;

    private static final String UPDATE_REQUEST = """
            {
                "question": "Nuova domanda",
                "answer": "Nuova risposta",
                "version": 3,
                "token": "token-di-prova"
            }
            """;

    private static final String DUPLICATE_REQUEST = """
            {
                "subjectId": 5
            }
            """;


    @BeforeEach
    void setUp() {

        //Prepariamo il controller e la gestione degli errori
        mockMvc = MockMvcBuilders
                .standaloneSetup(new GroupFlashcardController(shareService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }


    //Prepariamo una flashcard condivisa per i test
    private GroupFlashcardResponse response(
            Long id,
            boolean owner,
            boolean canEdit
    ) {

        return new GroupFlashcardResponse(
                id,
                1L,
                "Cos'è Java?",
                "Un linguaggio di programmazione",
                3L,
                owner,
                canEdit,
                Instant.parse("2026-11-10T10:00:00Z")
        );
    }


    @Test //Recuperiamo le flashcard condivise con il gruppo
    void getFlashcards_TestSuccess() throws Exception {

        when(shareService.getGroupFlashcards(GROUP_ID))
                .thenReturn(List.of(
                        response(10L, false, false),
                        response(11L, false, true)
                ));

        mockMvc.perform(get("/groups/{groupId}/flashcards", GROUP_ID))

                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].flashcardId").value(10))
                .andExpect(jsonPath("$[0].question").value("Cos'è Java?"))
                .andExpect(jsonPath("$[0].owner").value(false))
                .andExpect(jsonPath("$[0].canEdit").value(false))
                .andExpect(jsonPath("$[1].flashcardId").value(11))
                .andExpect(jsonPath("$[1].canEdit").value(true));

        verify(shareService).getGroupFlashcards(GROUP_ID);
    }


    @Test //Un gruppo può non avere flashcard condivise
    void getFlashcards_TestEmptyList() throws Exception {

        when(shareService.getGroupFlashcards(GROUP_ID))
                .thenReturn(List.of());

        mockMvc.perform(get("/groups/{groupId}/flashcards", GROUP_ID))

                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        verify(shareService).getGroupFlashcards(GROUP_ID);
    }


    @Test //Un utente esterno non può vedere le flashcard del gruppo
    void getFlashcards_TestNotMember() throws Exception {

        when(shareService.getGroupFlashcards(GROUP_ID))
                .thenThrow(new GroupAccessDeniedException(
                        "Non fai parte del gruppo"
                ));

        mockMvc.perform(get("/groups/{groupId}/flashcards", GROUP_ID))

                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GROUP_ACCESS_DENIED"));

        verify(shareService).getGroupFlashcards(GROUP_ID);
    }


    @Test //Recuperiamo una singola flashcard del gruppo
    void getFlashcard_TestSuccess() throws Exception {

        when(shareService.getGroupFlashcard(GROUP_ID, CARD_ID))
                .thenReturn(response(CARD_ID, false, true));

        mockMvc.perform(get(
                        "/groups/{groupId}/flashcards/{cardId}",
                        GROUP_ID,
                        CARD_ID
                ))

                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flashcardId").value(10))
                .andExpect(jsonPath("$.ownerId").value(1))
                .andExpect(jsonPath("$.question").value("Cos'è Java?"))
                .andExpect(jsonPath("$.answer").value("Un linguaggio di programmazione"))
                .andExpect(jsonPath("$.version").value(3))
                .andExpect(jsonPath("$.owner").value(false))
                .andExpect(jsonPath("$.canEdit").value(true))
                .andExpect(jsonPath("$.updatedAt").exists());

        verify(shareService).getGroupFlashcard(GROUP_ID, CARD_ID);
    }


    @Test //Non recuperiamo una flashcard inesistente
    void getFlashcard_TestNotFound() throws Exception {

        when(shareService.getGroupFlashcard(GROUP_ID, CARD_ID))
                .thenThrow(new FlashcardNotFoundException(CARD_ID));

        mockMvc.perform(get(
                        "/groups/{groupId}/flashcards/{cardId}",
                        GROUP_ID,
                        CARD_ID
                ))

                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FLASHCARD_NOT_FOUND"));

        verify(shareService).getGroupFlashcard(GROUP_ID, CARD_ID);
    }


    @Test //Modifica corretta di una flashcard condivisa
    void updateFlashcard_TestSuccess() throws Exception {

        FlashcardUpdateRequest request = new FlashcardUpdateRequest(
                "Nuova domanda",
                "Nuova risposta",
                3L,
                "token-di-prova"
        );

        GroupFlashcardResponse updated = new GroupFlashcardResponse(
                CARD_ID,
                1L,
                "Nuova domanda",
                "Nuova risposta",
                4L,
                false,
                true,
                Instant.parse("2026-11-12T10:00:00Z")
        );

        when(shareService.updateGroupFlashcard(GROUP_ID, CARD_ID, request))
                .thenReturn(updated);

        mockMvc.perform(put(
                        "/groups/{groupId}/flashcards/{cardId}",
                        GROUP_ID,
                        CARD_ID
                )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_REQUEST))

                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flashcardId").value(10))
                .andExpect(jsonPath("$.question").value("Nuova domanda"))
                .andExpect(jsonPath("$.answer").value("Nuova risposta"))
                .andExpect(jsonPath("$.version").value(4))
                .andExpect(jsonPath("$.canEdit").value(true));

        verify(shareService).updateGroupFlashcard(GROUP_ID, CARD_ID, request);
    }


    @Test //Non accettiamo una domanda vuota
    void updateFlashcard_TestInvalidQuestion() throws Exception {

        String request = """
                {
                    "question": "",
                    "answer": "Nuova risposta",
                    "version": 3,
                    "token": "token-di-prova"
                }
                """;

        mockMvc.perform(put(
                        "/groups/{groupId}/flashcards/{cardId}",
                        GROUP_ID,
                        CARD_ID
                )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))

                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields.question").exists());

        verifyNoInteractions(shareService);
    }


    @Test //Non modifichiamo una versione vecchia della flashcard
    void updateFlashcard_TestOldVersion() throws Exception {

        FlashcardUpdateRequest request = new FlashcardUpdateRequest(
                "Nuova domanda",
                "Nuova risposta",
                3L,
                "token-di-prova"
        );

        when(shareService.updateGroupFlashcard(GROUP_ID, CARD_ID, request))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "La flashcard è stata modificata da un altro utente"
                ));

        mockMvc.perform(put(
                        "/groups/{groupId}/flashcards/{cardId}",
                        GROUP_ID,
                        CARD_ID
                )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_REQUEST))

                .andExpect(status().isConflict());

        verify(shareService).updateGroupFlashcard(GROUP_ID, CARD_ID, request);
    }


    @Test //Un Viewer non può modificare la flashcard
    void updateFlashcard_TestViewerDenied() throws Exception {

        FlashcardUpdateRequest request = new FlashcardUpdateRequest(
                "Nuova domanda",
                "Nuova risposta",
                3L,
                "token-di-prova"
        );

        when(shareService.updateGroupFlashcard(GROUP_ID, CARD_ID, request))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Non hai il permesso Editor"
                ));

        mockMvc.perform(put(
                        "/groups/{groupId}/flashcards/{cardId}",
                        GROUP_ID,
                        CARD_ID
                )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_REQUEST))

                .andExpect(status().isForbidden());

        verify(shareService).updateGroupFlashcard(GROUP_ID, CARD_ID, request);
    }


    @Test //Duplichiamo una flashcard in una materia personale
    void duplicateFlashcard_TestSuccess() throws Exception {

        FlashcardDuplicateRequest request =
                new FlashcardDuplicateRequest(SUBJECT_ID);

        Instant now = Instant.parse("2026-11-12T10:00:00Z");

        FlashcardResponse copy = new FlashcardResponse(
                50L,
                SUBJECT_ID,
                "Cos'è Java?",
                "Un linguaggio di programmazione",
                now,
                now,
                0L
        );

        when(shareService.duplicate(GROUP_ID, CARD_ID, request))
                .thenReturn(copy);

        mockMvc.perform(post(
                        "/groups/{groupId}/flashcards/{cardId}/duplicate",
                        GROUP_ID,
                        CARD_ID
                )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(DUPLICATE_REQUEST))

                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(50))
                .andExpect(jsonPath("$.subjectId").value(5))
                .andExpect(jsonPath("$.question").value("Cos'è Java?"))
                .andExpect(jsonPath("$.answer").value("Un linguaggio di programmazione"))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.createdAt").exists());

        verify(shareService).duplicate(GROUP_ID, CARD_ID, request);
    }


    @Test //Non duplichiamo in una materia con id non valido
    void duplicateFlashcard_TestInvalidSubject() throws Exception {

        String request = """
                {
                    "subjectId": 0
                }
                """;

        mockMvc.perform(post(
                        "/groups/{groupId}/flashcards/{cardId}/duplicate",
                        GROUP_ID,
                        CARD_ID
                )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))

                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields.subjectId").exists());

        verifyNoInteractions(shareService);
    }


    @Test //Non duplichiamo in una materia inesistente
    void duplicateFlashcard_TestSubjectNotFound() throws Exception {

        FlashcardDuplicateRequest request =
                new FlashcardDuplicateRequest(SUBJECT_ID);

        when(shareService.duplicate(GROUP_ID, CARD_ID, request))
                .thenThrow(new SubjectNotFoundException(SUBJECT_ID));

        mockMvc.perform(post(
                        "/groups/{groupId}/flashcards/{cardId}/duplicate",
                        GROUP_ID,
                        CARD_ID
                )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(DUPLICATE_REQUEST))

                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SUBJECT_NOT_FOUND"));

        verify(shareService).duplicate(GROUP_ID, CARD_ID, request);
    }
}