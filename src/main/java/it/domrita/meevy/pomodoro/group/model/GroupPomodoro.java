
package it.domrita.meevy.pomodoro.group.model;

import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.calendar.model.GroupCalendarEvent;
import it.domrita.meevy.calendar.role.PomodoroStatus;
import it.domrita.meevy.calendar.role.StartMode;
import it.domrita.meevy.pomodoro.common.PomodoroSettings;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "group_pomodoro")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GroupPomodoro {

    /*
     * La sessione usa lo stesso ID dell'evento.
     * Non viene generato un secondo identificativo.
     */
    @Id
    @Column(name = "event_id")
    private Long eventId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private GroupCalendarEvent event;

    @Column(name = "study_duration_seconds", nullable = false)
    private int studyDurationSeconds;

    @Column(name = "break_duration_seconds", nullable = false)
    private int breakDurationSeconds;

    @Column(name = "cycle_count", nullable = false)
    private int cycleCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "start_mode", nullable = false, length = 15)
    private StartMode startMode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PomodoroStatus status;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "paused_at")
    private Instant pausedAt;

    @Column(name = "accumulated_pause_seconds", nullable = false)
    private long accumulatedPauseSeconds;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "actual_study_seconds", nullable = false)
    private long actualStudySeconds;

    /*
     * Crea la configurazione del Pomodoro condiviso.
     *
     * NOW: parte immediatamente.
     * SCHEDULED: resta READY fino all'avvio manuale.
     */
    public GroupPomodoro(
            GroupCalendarEvent event,
            int studyDurationSeconds,
            int breakDurationSeconds,
            int cycleCount,
            StartMode startMode
    ) {
        this.event = Objects.requireNonNull(event);
        this.startMode = Objects.requireNonNull(startMode);

        if (event.getType() != EventType.POMODORO_SESSION) {
            throw new IllegalArgumentException(
                    "L'evento deve essere di tipo POMODORO_SESSION."
            );
        }

        if (studyDurationSeconds <= 0
                || breakDurationSeconds <= 0
                || cycleCount <= 0) {
            throw new IllegalArgumentException(
                    "La configurazione del Pomodoro non è valida."
            );
        }

        this.studyDurationSeconds = studyDurationSeconds;
        this.breakDurationSeconds = breakDurationSeconds;
        this.cycleCount = cycleCount;

        // Verifica che il calcolo della durata non causi overflow.
        getTargetDurationSeconds();

        if (startMode == StartMode.NOW) {
            this.status = PomodoroStatus.RUNNING;
            this.startedAt = event.getScheduledStartAt();
        } else {
            this.status = PomodoroStatus.READY;
        }

        this.accumulatedPauseSeconds = 0;
        this.actualStudySeconds = 0;
    }

    /*
     * Calcola la durata complessiva dai cicli.
     *
     * Ogni ciclo comprende studio e pausa,
     * coerentemente con il Pomodoro personale.
     */
    public long getTargetDurationSeconds() {
        long cycleDuration =
                (long) studyDurationSeconds + breakDurationSeconds;

        try {
            return Math.multiplyExact(
                    cycleDuration,
                    (long) cycleCount
            );
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException(
                    "La durata totale del Pomodoro è troppo grande.",
                    ex
            );
        }
    }

    /*
     * Riutilizza la configurazione comune
     * già presente nel progetto.
     */
    public PomodoroSettings getSettings() {
        return new PomodoroSettings(
                studyDurationSeconds,
                breakDurationSeconds,
                getTargetDurationSeconds()
        );
    }

    public boolean isActive() {
        return status == PomodoroStatus.READY
                || status == PomodoroStatus.RUNNING
                || status == PomodoroStatus.PAUSED;
    }

    public boolean isFinished() {
        return status == PomodoroStatus.COMPLETED
                || status == PomodoroStatus.CANCELLED;
    }
}
