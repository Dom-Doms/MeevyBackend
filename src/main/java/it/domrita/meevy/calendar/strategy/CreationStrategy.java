
package it.domrita.meevy.calendar.strategy;

import it.domrita.meevy.calendar.dto.EventRequest;
import it.domrita.meevy.calendar.model.GroupCalendarEvent;
import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.user.model.User;

/*
 * Contratto comune per creare i diversi tipi di evento.
 *
 * Ogni strategia implementa il proprio comportamento.
 */
public interface CreationStrategy {

    EventType type();

    GroupCalendarEvent create(
            StudyGroup group,
            User creator,
            EventRequest request
    );
}
