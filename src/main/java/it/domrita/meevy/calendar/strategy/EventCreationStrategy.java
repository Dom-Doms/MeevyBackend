
package it.domrita.meevy.calendar.strategy;

import it.domrita.meevy.calendar.dto.EventRequest;
import it.domrita.meevy.calendar.model.GroupCalendarEvent;
import it.domrita.meevy.calendar.repository.EventRepository;
import it.domrita.meevy.calendar.role.EventType;

import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.user.model.User;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
//Questa strategia crea gli eventi generici
@Component
@RequiredArgsConstructor
public class EventCreationStrategy implements CreationStrategy {

    private final EventRepository eventRepository;

    @Override
    public EventType type() {
        return EventType.EVENT;
    }

    // Crea un evento informativo.Non gestisce iscrizioni o limiti partecipanti.

    @Override
    public GroupCalendarEvent create(
            StudyGroup group,
            User creator,
            EventRequest request
    ) {
        if (request.type() != type()) {
            throw new IllegalArgumentException(
                    "Tipo di evento non valido."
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

        return eventRepository.save(event);
    }
}
