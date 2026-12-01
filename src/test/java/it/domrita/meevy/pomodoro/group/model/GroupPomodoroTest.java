
package it.domrita.meevy.pomodoro.group.model;

import it.domrita.meevy.calendar.CalendarTestData;
import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.calendar.role.PomodoroStatus;
import it.domrita.meevy.calendar.role.StartMode;
import it.domrita.meevy.pomodoro.common.PomodoroPhase;
import it.domrita.meevy.pomodoro.group.dto.GroupPomodoroResponse;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class GroupPomodoroTest {

    private static final Instant START =
            Instant.parse("2026-11-30T12:00:00Z");

    /*
     * Configurazione comune:
     * 60 secondi di studio, 20 di pausa, 2 cicli.
     * Durata totale: 160 secondi.
     */
    private GroupPomodoro create(StartMode mode) {
        return new GroupPomodoro(
                CalendarTestData.event(
                        EventType.POMODORO_SESSION,
                        CalendarTestData.user(CalendarTestData.CREATOR_ID),
                        START,
                        START.plusSeconds(160)
                ),
                60,
                20,
                2,
                mode
        );
    }

    @Test
    void startsNow() {
        GroupPomodoro p = create(StartMode.NOW);

        assertEquals(PomodoroStatus.RUNNING, p.getStatus());
        assertEquals(START, p.getStartedAt());
        assertEquals(160, p.getTargetDurationSeconds());
        assertTrue(p.isActive());
    }

    @Test
    void startsScheduled() {
        GroupPomodoro p = create(StartMode.SCHEDULED);

        assertEquals(PomodoroStatus.READY, p.getStatus());
        assertNull(p.getStartedAt());

        p.start(START.plusSeconds(10));

        assertEquals(PomodoroStatus.RUNNING, p.getStatus());
        assertEquals(START.plusSeconds(10), p.getStartedAt());
    }

    @Test
    void rejectsEarlyStart() {
        GroupPomodoro p = create(StartMode.SCHEDULED);

        assertThrows(IllegalStateException.class,
                () -> p.start(START.minusSeconds(1)));

        assertEquals(PomodoroStatus.READY, p.getStatus());
        assertNull(p.getStartedAt());
    }

    @Test
    void rejectsInvalidActions() {
        GroupPomodoro p = create(StartMode.SCHEDULED);

        // READY: non può essere sospeso o ripreso.
        assertThrows(IllegalStateException.class,
                () -> p.pause(START));
        assertThrows(IllegalStateException.class,
                () -> p.resume(START));

        p.start(START);

        // RUNNING: non può essere avviato di nuovo.
        assertThrows(IllegalStateException.class,
                () -> p.start(START.plusSeconds(1)));

        p.pause(START.plusSeconds(10));

        // PAUSED: non può essere sospeso due volte.
        assertThrows(IllegalStateException.class,
                () -> p.pause(START.plusSeconds(11)));

        assertEquals(PomodoroStatus.PAUSED, p.getStatus());
    }

    @Test
    void pausesAndResumes() {
        GroupPomodoro p = create(StartMode.NOW);

        p.pause(START.plusSeconds(30));

        assertEquals(PomodoroStatus.PAUSED, p.getStatus());
        assertEquals(30, p.elapsedSeconds(START.plusSeconds(60)));

        // Trascorrono 30 secondi di pausa manuale.
        p.resume(START.plusSeconds(60));

        assertEquals(PomodoroStatus.RUNNING, p.getStatus());
        assertNull(p.getPausedAt());
        assertEquals(30, p.getAccumulatedPauseSeconds());

        // Altri 20 secondi di studio/pausa programmata.
        assertEquals(50, p.elapsedSeconds(START.plusSeconds(80)));
    }

    @Test
    void cancelsReady() {
        GroupPomodoro p = create(StartMode.SCHEDULED);

        p.cancel(START.plusSeconds(5));

        assertEquals(PomodoroStatus.CANCELLED, p.getStatus());
        assertEquals(0, p.getActualStudySeconds());
        assertTrue(p.isFinished());
        assertNotNull(p.getEndedAt());
    }

    @Test
    void cancelsRunning() {
        GroupPomodoro p = create(StartMode.NOW);

        // 60 studio + 20 pausa + 15 studio = 75 studiati.
        p.cancel(START.plusSeconds(95));

        assertEquals(PomodoroStatus.CANCELLED, p.getStatus());
        assertEquals(75, p.getActualStudySeconds());
        assertEquals(START.plusSeconds(95), p.getEndedAt());
    }

    @Test
    void cancelsPaused() {
        GroupPomodoro p = create(StartMode.NOW);

        p.pause(START.plusSeconds(45));
        p.cancel(START.plusSeconds(85));

        // I 40 secondi di pausa manuale non sono studio.
        assertEquals(PomodoroStatus.CANCELLED, p.getStatus());
        assertEquals(45, p.getActualStudySeconds());
        assertEquals(40, p.getAccumulatedPauseSeconds());
        assertNull(p.getPausedAt());
    }

    @Test
    void finishesOnTime() {
        GroupPomodoro p = create(StartMode.NOW);

        assertFalse(p.checkExpiration(START.plusSeconds(159)));
        assertTrue(p.checkExpiration(START.plusSeconds(160)));

        assertEquals(PomodoroStatus.COMPLETED, p.getStatus());
        assertEquals(120, p.getActualStudySeconds());
        assertEquals(START.plusSeconds(160), p.getEndedAt());

        // Una sessione completata non termina una seconda volta.
        assertFalse(p.checkExpiration(START.plusSeconds(200)));
    }

    @Test
    void finishesAfterPause() {
        GroupPomodoro p = create(StartMode.NOW);

        p.pause(START.plusSeconds(40));
        p.resume(START.plusSeconds(80));

        // La pausa manuale sposta la fine di 40 secondi.
        assertFalse(p.checkExpiration(START.plusSeconds(199)));
        assertTrue(p.checkExpiration(START.plusSeconds(200)));

        assertEquals(PomodoroStatus.COMPLETED, p.getStatus());
        assertEquals(START.plusSeconds(200), p.getEndedAt());
        assertEquals(120, p.getActualStudySeconds());
    }

    @Test
    void rejectsFinishedActions() {
        GroupPomodoro p = create(StartMode.NOW);
        p.checkExpiration(START.plusSeconds(160));

        assertThrows(IllegalStateException.class,
                () -> p.pause(START.plusSeconds(161)));
        assertThrows(IllegalStateException.class,
                () -> p.resume(START.plusSeconds(161)));
        assertThrows(IllegalStateException.class,
                () -> p.cancel(START.plusSeconds(161)));

        assertEquals(PomodoroStatus.COMPLETED, p.getStatus());
    }

    @Test
    void calculatesResponse() {
        GroupPomodoro p = create(StartMode.NOW);

        GroupPomodoroResponse response =
                GroupPomodoroResponse.from(
                        p, START.plusSeconds(70)
                );

        // Siamo nella pausa programmata del primo ciclo.
        assertEquals(PomodoroPhase.BREAK, response.phase());
        assertEquals(1, response.cycleNumber());
        assertEquals(10, response.remainingPhaseSeconds());
        assertEquals(90, response.remainingSessionSeconds());
        assertEquals(60, response.studiedSeconds());
    }

    @Test
    void rejectsBadSettings() {
        assertThrows(IllegalArgumentException.class,
                () -> new GroupPomodoro(
                        create(StartMode.NOW).getEvent(),
                        0, 20, 2, StartMode.NOW
                ));

        assertThrows(IllegalArgumentException.class,
                () -> new GroupPomodoro(
                        create(StartMode.NOW).getEvent(),
                        60, -1, 2, StartMode.NOW
                ));

        assertThrows(IllegalArgumentException.class,
                () -> new GroupPomodoro(
                        create(StartMode.NOW).getEvent(),
                        60, 20, 0, StartMode.NOW
                ));
    }
}
