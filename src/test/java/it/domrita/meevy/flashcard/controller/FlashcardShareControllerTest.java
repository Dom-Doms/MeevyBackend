package it.domrita.meevy.flashcard.controller;

import it.domrita.meevy.common.exception.GlobalExceptionHandler;
import it.domrita.meevy.flashcard.dto.FlashcardShareRequest;
import it.domrita.meevy.flashcard.dto.FlashcardShareResponse;
import it.domrita.meevy.flashcard.exception.FlashcardNotFoundException;
import it.domrita.meevy.flashcard.service.FlashcardShareService;
import it.domrita.meevy.group.exception.GroupAccessDeniedException;
import it.domrita.meevy.group.exception.GroupNotFoundException;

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
public class FlashcardShareControllerTest {

    @Mock
    private FlashcardShareService shareService;

    private MockMvc mockMvc;

    private static final Long CARD_ID = 10L;
    private static final Long GROUP_ID = 20L;
    private static final Long SHARE_ID = 30L;
    private static final Long USER_ID = 1L;

    private static final String VALID_REQUEST = """
            {
                "flashcardIds": [10],
                "groupIds": [20]
            }
            """;


    @BeforeEach
    void setUp() {

        //Prepariamo il controller e la gestione degli errori
        mockMvc = MockMvcBuilders
                .standaloneSetup(new FlashcardShareController(shareService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }


    //Prepariamo una risposta per i test
    private FlashcardShareResponse response() {

        return new FlashcardShareResponse(
                SHARE_ID,
                CARD_ID,
                GROUP_ID,
                "Gruppo Java",
                USER_ID,
                Instant.parse("2026-11-10T10:00:00Z")
        );
    }


    @Test //Condivisione corretta della flashcard
    void share_TestSuccess() throws Exception {

        FlashcardShareRequest request = new FlashcardShareRequest(
                List.of(CARD_ID),
                List.of(GROUP_ID)
        );

        when(shareService.share(request))
                .thenReturn(List.of(response()));

        mockMvc.perform(post("/flashcards/shares")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST))

                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(30))
                .andExpect(jsonPath("$[0].flashcardId").value(10))
                .andExpect(jsonPath("$[0].groupId").value(20))
                .andExpect(jsonPath("$[0].groupName").value("Gruppo Java"))
                .andExpect(jsonPath("$[0].sharedByUserId").value(1))
                .andExpect(jsonPath("$[0].sharedAt").exists());

        verify(shareService).share(request);
    }


    @Test //Non possiamo condividere senza indicare le flashcard
    void share_TestEmptyCards() throws Exception {

        String request = """
                {
                    "flashcardIds": [],
                    "groupIds": [20]
                }
                """;

        mockMvc.perform(post("/flashcards/shares")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))

                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields.flashcardIds").exists());

        verifyNoInteractions(shareService);
    }


    @Test //Non possiamo condividere senza indicare i gruppi
    void share_TestEmptyGroups() throws Exception {

        String request = """
                {
                    "flashcardIds": [10],
                    "groupIds": []
                }
                """;

        mockMvc.perform(post("/flashcards/shares")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))

                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields.groupIds").exists());

        verifyNoInteractions(shareService);
    }


    @Test //Non possiamo condividere con id non validi
    void share_TestInvalidIds() throws Exception {

        String request = """
                {
                    "flashcardIds": [10],
                    "groupIds": [0]
                }
                """;

        mockMvc.perform(post("/flashcards/shares")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))

                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(shareService);
    }


    @Test //Non accettiamo una richiesta con JSON non valido
    void share_TestInvalidJson() throws Exception {

        mockMvc.perform(post("/flashcards/shares")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"flashcardIds\": [10], \"groupIds\":"))

                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_JSON"));

        verifyNoInteractions(shareService);
    }


    @Test //Non possiamo condividere due volte con lo stesso gruppo
    void share_TestAlreadyShared() throws Exception {

        FlashcardShareRequest request = new FlashcardShareRequest(
                List.of(CARD_ID),
                List.of(GROUP_ID)
        );

        when(shareService.share(request))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Flashcard già condivisa con il gruppo"
                ));

        mockMvc.perform(post("/flashcards/shares")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST))

                .andExpect(status().isConflict());

        verify(shareService).share(request);
    }


    @Test //Un utente esterno non può condividere nel gruppo
    void share_TestNotMember() throws Exception {

        FlashcardShareRequest request = new FlashcardShareRequest(
                List.of(CARD_ID),
                List.of(GROUP_ID)
        );

        when(shareService.share(request))
                .thenThrow(new GroupAccessDeniedException(
                        "Non fai parte del gruppo"
                ));

        mockMvc.perform(post("/flashcards/shares")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST))

                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GROUP_ACCESS_DENIED"));

        verify(shareService).share(request);
    }


    @Test //Recuperiamo le condivisioni di una flashcard
    void getShares_TestSuccess() throws Exception {

        when(shareService.getShares(CARD_ID))
                .thenReturn(List.of(response()));

        mockMvc.perform(get("/flashcards/{cardId}/shares", CARD_ID))

                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(30))
                .andExpect(jsonPath("$[0].flashcardId").value(10))
                .andExpect(jsonPath("$[0].groupId").value(20))
                .andExpect(jsonPath("$[0].groupName").value("Gruppo Java"));

        verify(shareService).getShares(CARD_ID);
    }


    @Test //Una flashcard può non avere condivisioni
    void getShares_TestEmptyList() throws Exception {

        when(shareService.getShares(CARD_ID))
                .thenReturn(List.of());

        mockMvc.perform(get("/flashcards/{cardId}/shares", CARD_ID))

                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        verify(shareService).getShares(CARD_ID);
    }


    @Test //Non recuperiamo le condivisioni di una flashcard inesistente
    void getShares_TestNotFound() throws Exception {

        when(shareService.getShares(CARD_ID))
                .thenThrow(new FlashcardNotFoundException(CARD_ID));

        mockMvc.perform(get("/flashcards/{cardId}/shares", CARD_ID))

                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FLASHCARD_NOT_FOUND"));

        verify(shareService).getShares(CARD_ID);
    }


    @Test //Eliminazione corretta della condivisione
    void removeShare_TestSuccess() throws Exception {

        mockMvc.perform(delete(
                        "/flashcards/{cardId}/shares/{groupId}",
                        CARD_ID,
                        GROUP_ID
                ))

                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(shareService).removeShare(CARD_ID, GROUP_ID);
    }


    @Test //Non eliminiamo una condivisione da un gruppo inesistente
    void removeShare_TestGroupNotFound() throws Exception {

        doThrow(new GroupNotFoundException(GROUP_ID))
                .when(shareService)
                .removeShare(CARD_ID, GROUP_ID);

        mockMvc.perform(delete(
                        "/flashcards/{cardId}/shares/{groupId}",
                        CARD_ID,
                        GROUP_ID
                ))

                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("GROUP_NOT_FOUND"));

        verify(shareService).removeShare(CARD_ID, GROUP_ID);
    }
}