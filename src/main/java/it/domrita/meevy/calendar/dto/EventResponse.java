package it.domrita.meevy.calendar.dto;

import it.domrita.meevy.calendar.model.GroupCalendarEvent;
import it.domrita.meevy.calendar.role.EventType;

import java.time.Instant;

public record EventResponse(
        Long id,
        Long groupId,
        Long createdByUserId,
        EventType type,
        String title,
        String description,
        String location,
        Instant scheduledStartAt,
        Instant scheduledEndAt,
        Integer participantLimit,
        Instant createdAt,
        Instant updatedAt
) {

    // Converte l'entità in un DTO da restituire al client.
    public static EventResponse from(GroupCalendarEvent event) {
        return new EventResponse(
                event.getId(),
                event.getGroup().getId(),
                event.getCreator().getId(),
                event.getType(),
                event.getTitle(),
                event.getDescription(),
                event.getLocation(),
                event.getScheduledStartAt(),
                event.getScheduledEndAt(),
                event.getParticipantLimit(),
                event.getCreatedAt(),
                event.getUpdatedAt()
        );
    }
}