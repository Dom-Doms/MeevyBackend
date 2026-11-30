
package it.domrita.meevy.calendar.controller;

import it.domrita.meevy.calendar.CalendarTestData;
import it.domrita.meevy.calendar.dto.EventResponse;
import it.domrita.meevy.calendar.exception.EventNotFoundException;
import it.domrita.meevy.calendar.model.GroupCalendarEvent;
import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.calendar.service.CalendarService;
import it.domrita.meevy.common.exception.GlobalExceptionHandler;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CalendarController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class CalendarControllerTest {

    private static final String BASE =
            "/groups/10/calendar/events";

    private static final String PRESENCE_JSON = """
            {
              "type": "IN_PRESENCE_SESSION",
              "title": "Ripasso SQL",
              "description": "Preparazione esame",
              "location": "Biblioteca",
              "scheduledStartAt": "2099-01-10T15:00:00Z",
              "scheduledEndAt": "2099-01-10T17:00:00Z",
              "participantLimit": 3
            }
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CalendarService service;


    // ==================== CREAZIONE ====================

    @Test
    void createsPresence() throws Exception {

        GroupCalendarEvent event = CalendarTestData.event(
                EventType.IN_PRESENCE_SESSION
        );

        when(service.create(eq(10L), any()))
                .thenReturn(event);

        mvc.perform(post(BASE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PRESENCE_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(20))
                .andExpect(jsonPath("$.type")
                        .value("IN_PRESENCE_SESSION"))
                .andExpect(jsonPath("$.createdByUserId").value(1))
                .andExpect(jsonPath("$.participantLimit").value(3));

        verify(service).create(eq(10L), any());
    }

    @Test
    void rejectsBadCreate() throws Exception {

        mvc.perform(post(BASE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "IN_PRESENCE_SESSION",
                                  "title": " ",
                                  "scheduledStartAt": null,
                                  "scheduledEndAt": null
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields.title").exists());

        verifyNoInteractions(service);
    }

    @Test
    void rejectsOldType() throws Exception {

        // EVENT è stato eliminato dall'enum.
        mvc.perform(post(BASE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "EVENT",
                                  "title": "Conferenza"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_JSON"));

        verifyNoInteractions(service);
    }

    @Test
    void rejectsBadJson() throws Exception {

        mvc.perform(post(BASE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_JSON"));

        verifyNoInteractions(service);
    }


    // ==================== LETTURA ====================

    @Test
    void listsSessions() throws Exception {

        EventResponse event = EventResponse.from(
                CalendarTestData.event(
                        EventType.IN_PRESENCE_SESSION
                )
        );

        when(service.getEvents(
                eq(10L),
                any(Instant.class),
                any(Instant.class)
        )).thenReturn(List.of(event));

        mvc.perform(get(BASE)
                        .queryParam(
                                "from",
                                "2099-01-01T00:00:00Z"
                        )
                        .queryParam(
                                "to",
                                "2099-02-01T00:00:00Z"
                        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(20))
                .andExpect(jsonPath("$[0].type")
                        .value("IN_PRESENCE_SESSION"))
                .andExpect(jsonPath("$[0].title")
                        .value("Ripasso SQL"));
    }

    @Test
    void getsSession() throws Exception {

        EventResponse event = EventResponse.from(
                CalendarTestData.event(
                        EventType.IN_PRESENCE_SESSION
                )
        );

        when(service.getEvent(10L, 20L))
                .thenReturn(event);

        mvc.perform(get(BASE + "/20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(20))
                .andExpect(jsonPath("$.type")
                        .value("IN_PRESENCE_SESSION"))
                .andExpect(jsonPath("$.participantLimit").value(3));
    }

    @Test
    void rejectsMissingSession() throws Exception {

        when(service.getEvent(10L, 999L))
                .thenThrow(new EventNotFoundException(999L));

        mvc.perform(get(BASE + "/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code")
                        .value("EVENT_NOT_FOUND"));
    }


    // ==================== MODIFICA ====================

    @Test
    void updatesPresence() throws Exception {

        EventResponse event = EventResponse.from(
                CalendarTestData.event(
                        EventType.IN_PRESENCE_SESSION
                )
        );

        when(service.updateEvent(
                eq(10L), eq(20L), any()
        )).thenReturn(event);

        mvc.perform(put(BASE + "/20")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Ripasso SQL",
                                  "description": "Preparazione esame",
                                  "location": "Biblioteca",
                                  "scheduledStartAt": "2099-01-10T15:00:00Z",
                                  "scheduledEndAt": "2099-01-10T17:00:00Z",
                                  "participantLimit": 3
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(20))
                .andExpect(jsonPath("$.type")
                        .value("IN_PRESENCE_SESSION"));

        verify(service).updateEvent(
                eq(10L), eq(20L), any()
        );
    }

    @Test
    void rejectsBadUpdate() throws Exception {

        mvc.perform(put(BASE + "/20")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "",
                                  "participantLimit": 0
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("VALIDATION_ERROR"));

        verifyNoInteractions(service);
    }


    // ==================== ELIMINAZIONE ====================

    @Test
    void deletesPresence() throws Exception {

        mvc.perform(delete(BASE + "/20"))
                .andExpect(status().isNoContent());

        verify(service).deleteEvent(10L, 20L);
    }
}
