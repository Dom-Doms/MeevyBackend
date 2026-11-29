package it.domrita.meevy.calendar.controller;

import it.domrita.meevy.calendar.CalendarTestData;
import it.domrita.meevy.calendar.dto.ParticipantResponse;
import it.domrita.meevy.calendar.service.ParticipantService;
import it.domrita.meevy.common.exception.GlobalExceptionHandler;
import it.domrita.meevy.group.exception.GroupAccessDeniedException;
import it.domrita.meevy.group.exception.GroupNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ParticipantController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class ParticipantControllerTest {

    private static final String BASE = "/groups/10/calendar/events/20/participants";

    @Autowired private MockMvc mvc;
    @MockitoBean private ParticipantService service;

    private ParticipantResponse response(long userId) {
        return new ParticipantResponse(20L, userId, "Mario", "Rossi",
                Instant.parse("2026-11-29T10:00:00Z"));
    }

    @Test
    void joinsViaPutMe() throws Exception {
        when(service.join(10L, 20L)).thenReturn(response(2L));
        mvc.perform(put(BASE + "/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventId").value(20))
                .andExpect(jsonPath("$.userId").value(2))
                .andExpect(jsonPath("$.firstName").value("Mario"));
    }

    @Test
    void leavesViaDeleteMe() throws Exception {
        mvc.perform(delete(BASE + "/me")).andExpect(status().isNoContent());
        verify(service).leave(10L, 20L);
        verify(service, never()).remove(anyLong(), anyLong(), anyLong());
    }

    @Test
    void listsParticipants() throws Exception {
        when(service.getParticipants(10L, 20L)).thenReturn(List.of(response(2L), response(3L)));
        mvc.perform(get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].userId").value(3));
    }

    @Test
    void moderatorRemovesSpecificUser() throws Exception {
        mvc.perform(delete(BASE + "/3")).andExpect(status().isNoContent());
        verify(service).remove(10L, 20L, 3L);
    }

    @Test
    void outsidersCannotListParticipants() throws Exception {
        when(service.getParticipants(10L, 20L)).thenThrow(new GroupNotFoundException(10L));
        mvc.perform(get(BASE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("GROUP_NOT_FOUND"));
    }

    @Test
    void ordinaryMemberCannotRemoveSomeone() throws Exception {
        doThrow(new GroupAccessDeniedException("Non autorizzato"))
                .when(service).remove(10L, 20L, 3L);
        mvc.perform(delete(BASE + "/3"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GROUP_ACCESS_DENIED"));
    }

    @Test
    void fullSessionReturns409() throws Exception {
        when(service.join(10L, 20L)).thenThrow(new ResponseStatusException(
                HttpStatus.CONFLICT, "Posti esauriti"));
        mvc.perform(put(BASE + "/me"))
                .andExpect(status().isConflict());
    }
}
