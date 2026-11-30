
package it.domrita.meevy.pomodoro.group.model;
import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.calendar.model.GroupCalendarEvent;
import it.domrita.meevy.calendar.role.PomodoroStatus;
import it.domrita.meevy.calendar.role.StartMode;
import it.domrita.meevy.pomodoro.common.PomodoroSettings;
import it.domrita.meevy.pomodoro.common.PomodoroCycleCalculator;
import it.domrita.meevy.pomodoro.common.PomodoroCycleProgress;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.Instant;
import java.time.Duration;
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

    @Transient
    @Getter(AccessLevel.NONE)
    private PomodoroState currentState;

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
            transitionTo(PomodoroStatus.RUNNING);
            this.startedAt = event.getScheduledStartAt();
        } else {
            transitionTo(PomodoroStatus.READY);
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

    // Calcola il tempo trascorso senza contare le pause manuali.
    public long elapsedSeconds(Instant now) {
        Objects.requireNonNull(now);

        if (startedAt == null) {
            return 0;
        }

        Instant reference;

        if (status == PomodoroStatus.PAUSED) {
            reference = pausedAt;
        } else if (endedAt != null) {
            reference = endedAt;
        } else {
            reference = now;
        }

        if (reference.isBefore(startedAt)) {
            throw new IllegalArgumentException(
                    "L'orario non può precedere l'avvio."
            );
        }

        long elapsed = Duration.between(
                startedAt,
                reference
        ).getSeconds() - accumulatedPauseSeconds;

        return Math.max(0, elapsed);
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


// I prossimi metodi non sono pubblici in quanto interni al modello


    //Avvia una sessione programmata.
    void begin(Instant now) {
        Objects.requireNonNull(now);

        if (now.isBefore(event.getScheduledStartAt())) {
            throw new IllegalStateException(
                    "La sessione non può iniziare prima dell'orario previsto."
            );
        }

        startedAt = now;
        transitionTo(PomodoroStatus.RUNNING);
    }

    // Registra l'inizio di una sospensione manuale.
    void suspend(Instant now) {
        Objects.requireNonNull(now);

        if (elapsedSeconds(now) >= getTargetDurationSeconds()) {
            throw new IllegalStateException(
                    "La sessione è già terminata."
            );
        }

        pausedAt = now;
        transitionTo(PomodoroStatus.PAUSED);
    }

    //Riprende il timer e conta la pausa appena conclusa.
    void continueFromPause(Instant now) {
        closeManualPause(now);
        transitionTo(PomodoroStatus.RUNNING);
    }

    //Completa la sessione e conta il tempo di studio programmato.
    void finish(Instant now) {
        Objects.requireNonNull(now);

        long elapsed = elapsedSeconds(now);

        PomodoroCycleProgress progress =
                PomodoroCycleCalculator.calculate(
                        getSettings(),
                        elapsed
                );

        if (status == PomodoroStatus.PAUSED) {
            closeManualPause(now);
        }

        actualStudySeconds = progress.plannedStudySeconds();
        endedAt = now;
        transitionTo(PomodoroStatus.COMPLETED);
    }

    //Annulla la sessione senza contare il tempo di studio.
    void abort(Instant now) {
        Objects.requireNonNull(now);

        // Conserva il tempo di studio prima dell'interruzione .
        long studySeconds = startedAt == null
                ? 0L
                : PomodoroCycleCalculator.calculate(
                getSettings(),
                elapsedSeconds(now)
        ).plannedStudySeconds();

        if (status == PomodoroStatus.PAUSED) {
            closeManualPause(now);
        } else if (status == PomodoroStatus.RUNNING) {
            elapsedSeconds(now);
        }

        actualStudySeconds = studySeconds;
        endedAt = now;
        transitionTo(PomodoroStatus.CANCELLED);
    }

    //Completa automaticamente una sessione scaduta.
    boolean finishIfExpired(Instant now) {
        Objects.requireNonNull(now);

        if (elapsedSeconds(now) < getTargetDurationSeconds()) {
            return false;
        }

        Instant expectedEnd = startedAt.plusSeconds(
                Math.addExact(
                        getTargetDurationSeconds(),
                        accumulatedPauseSeconds
                )
        );

        finish(expectedEnd);

        return true;
    }

    //Chiude una pausa manuale.
    private void closeManualPause(Instant now) {
        Objects.requireNonNull(now);

        if (now.isBefore(pausedAt)) {
            throw new IllegalArgumentException(
                    "L'orario precede l'inizio della pausa."
            );
        }

        accumulatedPauseSeconds = Math.addExact(
                accumulatedPauseSeconds,
                Duration.between(pausedAt, now).getSeconds()
        );

        pausedAt = null;
    }


    //Restituisce lo State corrente
    private PomodoroState currentState() {
        if (currentState == null) {
            currentState = createState(status);
        }

        return currentState;
    }

    //Crea lo State corrispondente al valore del Pomodoro.
    private static PomodoroState createState(PomodoroStatus status) {
        return switch (Objects.requireNonNull(status)) {
            case READY -> new ReadyState();
            case RUNNING -> new RunningState();
            case PAUSED -> new PausedState();
            case COMPLETED -> new CompletedState();
            case CANCELLED -> new CancelledState();
        };
    }

    //Esegue una transizione aggiornando insieme lo stato e l'oggetto State corrente.
    private void transitionTo(PomodoroStatus newStatus) {
        PomodoroState nextState = createState(newStatus);

        this.status = newStatus;
        this.currentState = nextState;
    }

    // Ricostruisce lo State quando Hibernate carica o ricarica la sessione dal database.
    @PostLoad
    private void restoreState() {
        this.currentState = createState(status);
    }

    //Delega le operazioni allo State corrente.
    public void start(Instant now) {
        currentState().start(this, now);
    }

    public void pause(Instant now) {
        currentState().pause(this, now);
    }

    public void resume(Instant now) {
        currentState().resume(this, now);
    }

    public void cancel(Instant now) {
        currentState().cancel(this, now);
    }

    public boolean checkExpiration(Instant now) {
        return currentState().finishIfExpired(this, now);
    }
}
