package it.domrita.meevy.flashcard.controller;

import it.domrita.meevy.common.exception.GlobalExceptionHandler;
import it.domrita.meevy.flashcard.dto.FlashcardEditorResponse;
import it.domrita.meevy.flashcard.exception.FlashcardNotFoundException;
import it.domrita.meevy.flashcard.service.FlashcardEditorService;
import it.domrita.meevy.group.exception.GroupNotFoundException;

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
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;


@ExtendWith(MockitoExtension.class)
public class FlashcardEditorControllerTest {

    @Mock
    private FlashcardEditorService editorService;

    private MockMvc mockMvc;

    private static final Long CARD_ID = 10L;
    private static final Long GROUP_ID = 20L;
    private static final Long USER_ID = 2L;


    @BeforeEach
    void setUp() {

        //Prepariamo il controller e la gestione degli errori
        mockMvc = MockMvcBuilders
                .standaloneSetup(new FlashcardEditorController(editorService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }


    //Prepariamo i dati di un Editor
    private FlashcardEditorResponse response() {

        return new FlashcardEditorResponse(
                USER_ID,
                "Anna",
                "Rossi",
                Instant.parse("2026-11-10T10:00:00Z")
        );
    }


    @Test //Recuperiamo gli Editor della flashcard
    void getEditors_TestSuccess() throws Exception {

        when(editorService.getEditors(CARD_ID, GROUP_ID))
                .thenReturn(List.of(response()));

        mockMvc.perform(get(
                        "/flashcards/{cardId}/shares/{groupId}/editors",
                        CARD_ID,
                        GROUP_ID
                ))

                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].userId").value(2))
                .andExpect(jsonPath("$[0].firstName").value("Anna"))
                .andExpect(jsonPath("$[0].lastName").value("Rossi"))
                .andExpect(jsonPath("$[0].grantedAt").exists());

        verify(editorService).getEditors(CARD_ID, GROUP_ID);
    }


    @Test //Una flashcard può non avere Editor
    void getEditors_TestEmptyList() throws Exception {

        when(editorService.getEditors(CARD_ID, GROUP_ID))
                .thenReturn(List.of());

        mockMvc.perform(get(
                        "/flashcards/{cardId}/shares/{groupId}/editors",
                        CARD_ID,
                        GROUP_ID
                ))

                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        verify(editorService).getEditors(CARD_ID, GROUP_ID);
    }


    @Test //Non recuperiamo gli Editor di una flashcard inesistente
    void getEditors_TestFlashcardNotFound() throws Exception {

        when(editorService.getEditors(CARD_ID, GROUP_ID))
                .thenThrow(new FlashcardNotFoundException(CARD_ID));

        mockMvc.perform(get(
                        "/flashcards/{cardId}/shares/{groupId}/editors",
                        CARD_ID,
                        GROUP_ID
                ))

                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FLASHCARD_NOT_FOUND"));

        verify(editorService).getEditors(CARD_ID, GROUP_ID);
    }


    @Test //Non recuperiamo Editor da un gruppo inesistente
    void getEditors_TestGroupNotFound() throws Exception {

        when(editorService.getEditors(CARD_ID, GROUP_ID))
                .thenThrow(new GroupNotFoundException(GROUP_ID));

        mockMvc.perform(get(
                        "/flashcards/{cardId}/shares/{groupId}/editors",
                        CARD_ID,
                        GROUP_ID
                ))

                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("GROUP_NOT_FOUND"));

        verify(editorService).getEditors(CARD_ID, GROUP_ID);
    }


    @Test //Assegniamo correttamente il permesso Editor
    void grantEditor_TestSuccess() throws Exception {

        mockMvc.perform(post(
                        "/flashcards/{cardId}/shares/{groupId}/editors/{userId}",
                        CARD_ID,
                        GROUP_ID,
                        USER_ID
                ))

                .andExpect(status().isCreated())
                .andExpect(content().string(""));

        verify(editorService).grantEditor(CARD_ID, GROUP_ID, USER_ID);
    }


    @Test //Non assegniamo due volte lo stesso permesso
    void grantEditor_TestAlreadyEditor() throws Exception {

        doThrow(new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Il membro ha già il permesso Editor"
        ))
                .when(editorService)
                .grantEditor(CARD_ID, GROUP_ID, USER_ID);

        mockMvc.perform(post(
                        "/flashcards/{cardId}/shares/{groupId}/editors/{userId}",
                        CARD_ID,
                        GROUP_ID,
                        USER_ID
                ))

                .andExpect(status().isConflict());

        verify(editorService).grantEditor(CARD_ID, GROUP_ID, USER_ID);
    }


    @Test //Non assegniamo il permesso a un membro inesistente
    void grantEditor_TestMemberNotFound() throws Exception {

        doThrow(new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Membro non trovato"
        ))
                .when(editorService)
                .grantEditor(CARD_ID, GROUP_ID, USER_ID);

        mockMvc.perform(post(
                        "/flashcards/{cardId}/shares/{groupId}/editors/{userId}",
                        CARD_ID,
                        GROUP_ID,
                        USER_ID
                ))

                .andExpect(status().isNotFound());

        verify(editorService).grantEditor(CARD_ID, GROUP_ID, USER_ID);
    }


    @Test //Il proprietario non deve ricevere il permesso Editor
    void grantEditor_TestOwner() throws Exception {

        doThrow(new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Il proprietario può già modificare la flashcard"
        ))
                .when(editorService)
                .grantEditor(CARD_ID, GROUP_ID, USER_ID);

        mockMvc.perform(post(
                        "/flashcards/{cardId}/shares/{groupId}/editors/{userId}",
                        CARD_ID,
                        GROUP_ID,
                        USER_ID
                ))

                .andExpect(status().isBadRequest());

        verify(editorService).grantEditor(CARD_ID, GROUP_ID, USER_ID);
    }


    @Test //Revoca corretta del permesso Editor
    void revokeEditor_TestSuccess() throws Exception {

        mockMvc.perform(delete(
                        "/flashcards/{cardId}/shares/{groupId}/editors/{userId}",
                        CARD_ID,
                        GROUP_ID,
                        USER_ID
                ))

                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(editorService).revokeEditor(CARD_ID, GROUP_ID, USER_ID);
    }


    @Test //Non revochiamo un permesso inesistente
    void revokeEditor_TestNotFound() throws Exception {

        doThrow(new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Permesso Editor non trovato"
        ))
                .when(editorService)
                .revokeEditor(CARD_ID, GROUP_ID, USER_ID);

        mockMvc.perform(delete(
                        "/flashcards/{cardId}/shares/{groupId}/editors/{userId}",
                        CARD_ID,
                        GROUP_ID,
                        USER_ID
                ))

                .andExpect(status().isNotFound());

        verify(editorService).revokeEditor(CARD_ID, GROUP_ID, USER_ID);
    }
}