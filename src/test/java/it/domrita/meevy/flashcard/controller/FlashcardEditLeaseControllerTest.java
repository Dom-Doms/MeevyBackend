package it.domrita.meevy.flashcard.controller;

import it.domrita.meevy.common.exception.GlobalExceptionHandler;
import it.domrita.meevy.flashcard.dto.FlashcardLeaseResponse;
import it.domrita.meevy.flashcard.dto.LeaseTokenResponse;
import it.domrita.meevy.flashcard.exception.FlashcardNotFoundException;
import it.domrita.meevy.flashcard.service.FlashcardEditLeaseService;
import it.domrita.meevy.group.exception.GroupAccessDeniedException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;


@ExtendWith(MockitoExtension.class)
public class FlashcardEditLeaseControllerTest {

    @Mock
    private FlashcardEditLeaseService leaseService;

    private MockMvc mockMvc;

    private static final Long CARD_ID = 10L;
    private static final Long GROUP_ID = 20L;
    private static final Long USER_ID = 2L;

    private static final String TOKEN = "token-di-prova";

    private static final Instant START =
            Instant.parse("2026-11-29T10:00:00Z");

    private static final Instant END =
            Instant.parse("2026-11-29T10:02:00Z");


    @BeforeEach
    void setUp() {

        //Prepariamo il controller e la gestione degli errori
        mockMvc = MockMvcBuilders
                .standaloneSetup(new FlashcardEditLeaseController(leaseService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }


    //Prepariamo la risposta con il token della sessione
    private LeaseTokenResponse tokenResponse() {

        return new LeaseTokenResponse(TOKEN, END);
    }


    //Prepariamo lo stato di una sessione attiva
    private FlashcardLeaseResponse activeResponse() {

        return new FlashcardLeaseResponse(
                CARD_ID,
                USER_ID,
                true,
                START,
                END
        );
    }


    @Test //Il proprietario ottiene una sessione di modifica
    void acquireOwner_TestSuccess() throws Exception {

        when(leaseService.acquireOwner(CARD_ID))
                .thenReturn(tokenResponse());

        mockMvc.perform(post("/flashcards/{cardId}/lease", CARD_ID))

                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value(TOKEN))
                .andExpect(jsonPath("$.expiresAt").exists());

        verify(leaseService).acquireOwner(CARD_ID);
    }


    @Test //Non creiamo una seconda sessione se la flashcard è occupata
    void acquireOwner_TestAlreadyActive() throws Exception {

        when(leaseService.acquireOwner(CARD_ID))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "La flashcard è già in modifica"
                ));

        mockMvc.perform(post("/flashcards/{cardId}/lease", CARD_ID))

                .andExpect(status().isConflict());

        verify(leaseService).acquireOwner(CARD_ID);
    }


    @Test //Non otteniamo la sessione di una flashcard inesistente
    void acquireOwner_TestNotFound() throws Exception {

        when(leaseService.acquireOwner(CARD_ID))
                .thenThrow(new FlashcardNotFoundException(CARD_ID));

        mockMvc.perform(post("/flashcards/{cardId}/lease", CARD_ID))

                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FLASHCARD_NOT_FOUND"));

        verify(leaseService).acquireOwner(CARD_ID);
    }


    @Test //Un Editor ottiene una sessione per la flashcard del gruppo
    void acquireGroup_TestSuccess() throws Exception {

        when(leaseService.acquireGroup(GROUP_ID, CARD_ID))
                .thenReturn(tokenResponse());

        mockMvc.perform(post(
                        "/groups/{groupId}/flashcards/{cardId}/lease",
                        GROUP_ID,
                        CARD_ID
                ))

                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value(TOKEN))
                .andExpect(jsonPath("$.expiresAt").exists());

        verify(leaseService).acquireGroup(GROUP_ID, CARD_ID);
    }


    @Test //Un Viewer non può ottenere una sessione di modifica
    void acquireGroup_TestViewerDenied() throws Exception {

        when(leaseService.acquireGroup(GROUP_ID, CARD_ID))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Non hai il permesso Editor"
                ));

        mockMvc.perform(post(
                        "/groups/{groupId}/flashcards/{cardId}/lease",
                        GROUP_ID,
                        CARD_ID
                ))

                .andExpect(status().isForbidden());

        verify(leaseService).acquireGroup(GROUP_ID, CARD_ID);
    }


    @Test //Rinnoviamo correttamente la sessione di modifica
    void renew_TestSuccess() throws Exception {

        when(leaseService.renew(CARD_ID, TOKEN))
                .thenReturn(tokenResponse());

        mockMvc.perform(post(
                        "/flashcards/{cardId}/lease/renew",
                        CARD_ID
                )
                        .header("X-Edit-Token", TOKEN))

                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value(TOKEN))
                .andExpect(jsonPath("$.expiresAt").exists());

        verify(leaseService).renew(CARD_ID, TOKEN);
    }


    @Test //Non rinnoviamo una sessione senza il token
    void renew_TestMissingToken() throws Exception {

        mockMvc.perform(post(
                        "/flashcards/{cardId}/lease/renew",
                        CARD_ID
                ))

                .andExpect(status().isBadRequest());

        verifyNoInteractions(leaseService);
    }


    @Test //Liberiamo correttamente la sessione di modifica
    void release_TestSuccess() throws Exception {

        mockMvc.perform(delete(
                        "/flashcards/{cardId}/lease",
                        CARD_ID
                )
                        .header("X-Edit-Token", TOKEN))

                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(leaseService).release(CARD_ID, TOKEN);
    }


    @Test //Non liberiamo una sessione con un token non valido
    void release_TestWrongToken() throws Exception {

        doThrow(new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Questa sessione non ti appartiene"
        ))
                .when(leaseService)
                .release(CARD_ID, TOKEN);

        mockMvc.perform(delete(
                        "/flashcards/{cardId}/lease",
                        CARD_ID
                )
                        .header("X-Edit-Token", TOKEN))

                .andExpect(status().isForbidden());

        verify(leaseService).release(CARD_ID, TOKEN);
    }


    @Test //Il proprietario controlla se la flashcard è occupata
    void getOwnerStatus_TestActive() throws Exception {

        when(leaseService.getOwnerStatus(CARD_ID))
                .thenReturn(activeResponse());

        mockMvc.perform(get("/flashcards/{cardId}/lease", CARD_ID))

                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flashcardId").value(10))
                .andExpect(jsonPath("$.editorUserId").value(2))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.acquiredAt").exists())
                .andExpect(jsonPath("$.expiresAt").exists());

        verify(leaseService).getOwnerStatus(CARD_ID);
    }


    @Test //Non mostriamo l'Editor se modifica da un altro gruppo
    void getGroupStatus_TestHiddenEditor() throws Exception {

        FlashcardLeaseResponse response = new FlashcardLeaseResponse(
                CARD_ID,
                null,
                true,
                START,
                END
        );

        when(leaseService.getGroupStatus(GROUP_ID, CARD_ID))
                .thenReturn(response);

        mockMvc.perform(get(
                        "/groups/{groupId}/flashcards/{cardId}/lease",
                        GROUP_ID,
                        CARD_ID
                ))

                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flashcardId").value(10))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.editorUserId").doesNotExist())
                .andExpect(jsonPath("$.expiresAt").exists());

        verify(leaseService).getGroupStatus(GROUP_ID, CARD_ID);
    }


    @Test //Un utente esterno non può vedere lo stato della sessione
    void getGroupStatus_TestNotMember() throws Exception {

        when(leaseService.getGroupStatus(GROUP_ID, CARD_ID))
                .thenThrow(new GroupAccessDeniedException(
                        "Non fai parte del gruppo"
                ));

        mockMvc.perform(get(
                        "/groups/{groupId}/flashcards/{cardId}/lease",
                        GROUP_ID,
                        CARD_ID
                ))

                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GROUP_ACCESS_DENIED"));

        verify(leaseService).getGroupStatus(GROUP_ID, CARD_ID);
    }
}