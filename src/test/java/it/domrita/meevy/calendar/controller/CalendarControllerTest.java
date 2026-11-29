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

    private static final String BASE = "/groups/10/calendar/events";
    private static final String EVENT_JSON = """
            {
              "type": "EVENT",
              "title": "Conferenza SQL",
              "description": "Informazioni per il gruppo",
              "scheduledStartAt": "2099-01-10T15:00:00Z",
              "scheduledEndAt": "2099-01-10T16:00:00Z"
            }
            """;

    @Autowired private MockMvc mvc;
    @MockitoBean private CalendarService service;

    @Test
    void createsEventAndReturns201() throws Exception {
        GroupCalendarEvent event = CalendarTestData.event(EventType.EVENT);
        when(service.create(eq(10L), any())).thenReturn(event);

        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(EVENT_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(20))
                .andExpect(jsonPath("$.type").value("EVENT"))
                .andExpect(jsonPath("$.createdByUserId").value(1))
                .andExpect(jsonPath("$.participantLimit").isEmpty());

        verify(service).create(eq(10L), any());
    }

    @Test
    void rejectsMissingTitleAndDatesBeforeCallingService() throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("""
                {"type":"EVENT","title":" ","scheduledStartAt":null,"scheduledEndAt":null}
                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields.title").exists());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_JSON"));
        verifyNoInteractions(service);
    }

    @Test
    void listsEventsInRequestedRange() throws Exception {
        EventResponse event = EventResponse.from(CalendarTestData.event(EventType.EVENT));
        when(service.getEvents(eq(10L), any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(event));

        mvc.perform(get(BASE).queryParam("from", "2099-01-01T00:00:00Z")
                        .queryParam("to", "2099-02-01T00:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(20))
                .andExpect(jsonPath("$[0].title").value("Ripasso SQL"));
    }

    @Test
    void returnsSingleEventOr404() throws Exception {
        EventResponse event = EventResponse.from(CalendarTestData.event(EventType.IN_PRESENCE_SESSION));
        when(service.getEvent(10L, 20L)).thenReturn(event);
        mvc.perform(get(BASE + "/20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("IN_PRESENCE_SESSION"))
                .andExpect(jsonPath("$.participantLimit").value(3));

        when(service.getEvent(10L, 999L)).thenThrow(new EventNotFoundException(999L));
        mvc.perform(get(BASE + "/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EVENT_NOT_FOUND"));
    }

    @Test
    void updatesEventViaPut() throws Exception {
        EventResponse event = EventResponse.from(CalendarTestData.event(EventType.EVENT));
        when(service.updateEvent(eq(10L), eq(20L), any())).thenReturn(event);

        mvc.perform(put(BASE + "/20").contentType(MediaType.APPLICATION_JSON).content("""
                {
                  "title":"Ripasso SQL",
                  "scheduledStartAt":"2099-01-10T15:00:00Z",
                  "scheduledEndAt":"2099-01-10T16:00:00Z"
                }
                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(20));
        verify(service).updateEvent(eq(10L), eq(20L), any());
    }

    @Test
    void rejectsInvalidUpdateRequest() throws Exception {
        mvc.perform(put(BASE + "/20").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\",\"participantLimit\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verifyNoInteractions(service);
    }

    @Test
    void deletesEventWith204() throws Exception {
        mvc.perform(delete(BASE + "/20"))
                .andExpect(status().isNoContent());
        verify(service).deleteEvent(10L, 20L);
    }
}
