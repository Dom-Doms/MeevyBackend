package it.domrita.meevy.calendar.strategy;
import it.domrita.meevy.calendar.dto.EventRequest;
import it.domrita.meevy.calendar.model.GroupCalendarEvent;
import it.domrita.meevy.calendar.model.GroupEventParticipant;
import it.domrita.meevy.calendar.repository.EventRepository;
import it.domrita.meevy.calendar.repository.ParticipantRepository;
import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.calendar.role.StartMode;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.pomodoro.group.model.GroupPomodoro;
import it.domrita.meevy.pomodoro.group.repository.PomodoroRepository;
import it.domrita.meevy.user.model.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.time.DateTimeException;
import java.time.Instant;

@Component
@RequiredArgsConstructor
public class PomodoroStrategy implements CreationStrategy {

    private final EventRepository eventRepository;
    private final PomodoroRepository pomodoroRepository;
    private final ParticipantRepository participantRepository;

    @Override
    public EventType type() {
        return EventType.POMODORO_SESSION;
    }

    @Override
    public GroupCalendarEvent create(
            StudyGroup group,
            User creator,
            EventRequest request
    ) {
        if (request.type() != type()) {
            throw new IllegalArgumentException(
                    "Tipo di sessione non valido."
            );
        }

        Integer study = request.studyDurationSeconds();
        Integer rest = request.breakDurationSeconds();
        Integer cycles = request.cycleCount();
        StartMode mode = request.startMode();

        //Verifica la configurazione prima di salvare l'evento
        if (study == null || study <= 0
                || rest == null || rest <= 0
                || cycles == null || cycles <= 0
                || mode == null) {
            throw new IllegalArgumentException(
                    "Configurazione del Pomodoro non valida."
            );
        }

        if (request.scheduledEndAt() != null) {
            throw new IllegalArgumentException(
                    "La fine del Pomodoro viene calcolata dal server."
            );
        }

        Instant now = Instant.now();
        Instant start;

        if (mode == StartMode.NOW) {
            //Il timer parte quando viene creata la sessione
            if (request.scheduledStartAt() != null) {
                throw new IllegalArgumentException(
                        "L'avvio immediato non richiede una data."
                );
            }

            start = now;

        } else {
            //La sessione programmata resta READY fino all'avvio
            start = request.scheduledStartAt();

            if (start == null || !start.isAfter(now)) {
                throw new IllegalArgumentException(
                        "L'inizio programmato deve essere futuro."
                );
            }
        }

        Instant end;

        try {
            long cycleDuration = (long) study + rest;
            long totalDuration = Math.multiplyExact(
                    cycleDuration,
                    cycles.longValue()
            );

            end = start.plusSeconds(totalDuration);

        } catch (ArithmeticException | DateTimeException ex) {
            throw new IllegalArgumentException(
                    "Durata del Pomodoro non valida.",
                    ex
            );
        }

        //Crea l'evento nel calendario del gruppo
        GroupCalendarEvent event = new GroupCalendarEvent(
                group,
                creator,
                type(),
                request.title(),
                request.description(),
                null,
                start,
                end,
                request.participantLimit()
        );

        GroupCalendarEvent saved = eventRepository.saveAndFlush(event);

        //Crea il timer condiviso associato allo stesso evento
        GroupPomodoro pomodoro = new GroupPomodoro(
                saved,
                study,
                rest,
                cycles,
                mode
        );

        pomodoroRepository.save(pomodoro);

        //Il creatore partecipa automaticamente alla sessione
        GroupEventParticipant participant = new GroupEventParticipant(
                saved,
                creator,
                now
        );

        participantRepository.save(participant);

        return saved;
    }
}
