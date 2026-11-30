package it.domrita.meevy.pomodoro.group.dto;
import it.domrita.meevy.calendar.role.PomodoroStatus;
import it.domrita.meevy.calendar.role.StartMode;
import it.domrita.meevy.pomodoro.common.PomodoroCycleCalculator;
import it.domrita.meevy.pomodoro.common.PomodoroCycleProgress;
import it.domrita.meevy.pomodoro.common.PomodoroPhase;
import it.domrita.meevy.pomodoro.group.model.GroupPomodoro;
import java.time.Instant;
import java.util.Objects;

public record GroupPomodoroResponse(
        Long eventId,
        PomodoroStatus status,
        StartMode startMode,
        int studyDurationSeconds,
        int breakDurationSeconds,
        int cycleCount,
        PomodoroPhase phase,
        long cycleNumber,
        long remainingPhaseSeconds,
        long remainingSessionSeconds,
        long studiedSeconds,
        Instant startedAt,
        Instant pausedAt,
        Instant endedAt,
        Instant serverTime
) {

    public static GroupPomodoroResponse from(
            GroupPomodoro pomodoro,
            Instant now
    ) {
        Objects.requireNonNull(pomodoro);
        Objects.requireNonNull(now);

        // Calcola l'avanzamento utilizzando la logica già esistente del pomodoro
        PomodoroCycleProgress progress =
                PomodoroCycleCalculator.calculate(
                        pomodoro.getSettings(),
                        pomodoro.elapsedSeconds(now)
                );

        boolean finished = pomodoro.isFinished();

        // Durante la sessione mostra lo studio accumulato alla fine usa il valore salvato
        long studiedSeconds = finished
                ? pomodoro.getActualStudySeconds()
                : progress.plannedStudySeconds();

        return new GroupPomodoroResponse(
                pomodoro.getEventId(),
                pomodoro.getStatus(),
                pomodoro.getStartMode(),
                pomodoro.getStudyDurationSeconds(),
                pomodoro.getBreakDurationSeconds(),
                pomodoro.getCycleCount(),
                finished ? null : progress.phase(),
                progress.cycleNumber(),
                finished ? 0 : progress.remainingPhaseSeconds(),
                finished ? 0 : progress.remainingSessionSeconds(),
                studiedSeconds,
                pomodoro.getStartedAt(),
                pomodoro.getPausedAt(),
                pomodoro.getEndedAt(),
                now
        );
    }
}