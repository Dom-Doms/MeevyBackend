
package it.domrita.meevy.calendar.strategy;

import it.domrita.meevy.calendar.dto.EventRequest;
import it.domrita.meevy.calendar.model.GroupCalendarEvent;
import it.domrita.meevy.calendar.model.GroupEventParticipant;

import it.domrita.meevy.calendar.repository.EventRepository;
import it.domrita.meevy.calendar.repository.ParticipantRepository;
import it.domrita.meevy.calendar.role.EventType;

import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.user.model.User;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;

//Questa strategia crea le sessioni in presenza e iscrive automaticamente il creatore.

@Component
@RequiredArgsConstructor
public class PresenceCreationStrategy implements CreationStrategy {

    private final EventRepository eventRepository;
    private final ParticipantRepository participantRepository;

    @Override
    public EventType type() {
        return EventType.IN_PRESENCE_SESSION;
    }

    // Crea una sessione in presenza. Richiede luogo e limite partecipanti.
     // Il creatore viene iscritto automaticamente.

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

        // Non permette di creare una sessione già terminata.
        // Sono invece ammesse sessioni già iniziate ma ancora in corso.

        if (request.scheduledEndAt() != null
                && !request.scheduledEndAt().isAfter(Instant.now())) {

            throw new IllegalArgumentException(
                    "Non è possibile creare una sessione già terminata."
            );
        }

        GroupCalendarEvent event = new GroupCalendarEvent(
                group,
                creator,
                type(),
                request.title(),
                request.description(),
                request.location(),
                request.scheduledStartAt(),
                request.scheduledEndAt(),
                request.participantLimit()
        );

        // Occorre un ID prima di creare la partecipazione.
        GroupCalendarEvent saved = eventRepository.saveAndFlush(event);

        GroupEventParticipant participant = new GroupEventParticipant(
                saved,
                creator,
                Instant.now()
        );

        participantRepository.save(participant);

        return saved;
    }
}
