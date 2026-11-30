
package it.domrita.meevy.pomodoro.group.controller;

import it.domrita.meevy.calendar.exception.EventNotFoundException;
import it.domrita.meevy.calendar.role.PomodoroStatus;
import it.domrita.meevy.calendar.role.StartMode;
import it.domrita.meevy.common.exception.GlobalExceptionHandler;
import it.domrita.meevy.group.exception.GroupNotFoundException;
import it.domrita.meevy.pomodoro.common.PomodoroPhase;
import it.domrita.meevy.pomodoro.group.dto.GroupPomodoroResponse;
import it.domrita.meevy.pomodoro.group.service.GroupPomodoroService;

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

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PomodoroController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class PomodoroControllerTest {

    private static final String BASE =
            "/groups/10/calendar/events/20/pomodoro";

    private static final Instant START =
            Instant.parse("2026-11-30T12:00:00Z");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private GroupPomodoroService service;

    // Prepara una risposta del timer senza database.
    private GroupPomodoroResponse response(PomodoroStatus status) {

        boolean finished = status == PomodoroStatus.COMPLETED
                || status == PomodoroStatus.CANCELLED;

        return new GroupPomodoroResponse(
                20L,
                status,
                StartMode.NOW,
                60,
                20,
                2,
                finished ? null : PomodoroPhase.STUDY,
                1,
                finished ? 0 : 50,
                finished ? 0 : 150,
                10,
                START,
                status == PomodoroStatus.PAUSED
                        ? START.plusSeconds(10) : null,
                finished ? START.plusSeconds(10) : null,
                START.plusSeconds(10)
        );
    }

    @Test
    void reads() throws Exception {
        when(service.getState(10L, 20L))
                .thenReturn(response(PomodoroStatus.RUNNING));

        mvc.perform(get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventId").value(20))
                .andExpect(jsonPath("$.status").value("RUNNING"))
                .andExpect(jsonPath("$.remainingSessionSeconds").value(150));

        verify(service).getState(10L, 20L);
    }

    @Test
    void starts() throws Exception {
        when(service.start(10L, 20L))
                .thenReturn(response(PomodoroStatus.RUNNING));

        mvc.perform(post(BASE + "/start"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RUNNING"));

        verify(service).start(10L, 20L);
    }

    @Test
    void pauses() throws Exception {
        when(service.pause(10L, 20L))
                .thenReturn(response(PomodoroStatus.PAUSED));

        mvc.perform(post(BASE + "/pause"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAUSED"));

        verify(service).pause(10L, 20L);
    }

    @Test
    void resumes() throws Exception {
        when(service.resume(10L, 20L))
                .thenReturn(response(PomodoroStatus.RUNNING));

        mvc.perform(post(BASE + "/resume"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RUNNING"));

        verify(service).resume(10L, 20L);
    }

    @Test
    void cancels() throws Exception {
        when(service.cancel(10L, 20L))
                .thenReturn(response(PomodoroStatus.CANCELLED));

        mvc.perform(post(BASE + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.studiedSeconds").value(10));

        verify(service).cancel(10L, 20L);
    }

    @Test
    void rejectsInvalidAction() throws Exception {
        when(service.pause(10L, 20L))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Transizione non consentita"
                ));

        mvc.perform(post(BASE + "/pause"))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectsOutsider() throws Exception {
        when(service.getState(10L, 20L))
                .thenThrow(new GroupNotFoundException(10L));

        mvc.perform(get(BASE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code")
                        .value("GROUP_NOT_FOUND"));
    }

    @Test
    void rejectsMissingEvent() throws Exception {
        when(service.getState(10L, 20L))
                .thenThrow(new EventNotFoundException(20L));

        mvc.perform(get(BASE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code")
                        .value("EVENT_NOT_FOUND"));
    }
}
