package it.domrita.meevy.calendar.dto;

import it.domrita.meevy.calendar.CalendarTestData;
import it.domrita.meevy.calendar.model.GroupCalendarEvent;
import it.domrita.meevy.calendar.model.GroupEventParticipant;
import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.user.model.User;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CalendarDtoTest {

    @Test
    void mapsCalendarEventToResponse() {
        GroupCalendarEvent event = CalendarTestData.event(EventType.IN_PRESENCE_SESSION);
        EventResponse dto = EventResponse.from(event);
        assertEquals(Long.valueOf(20L), dto.id());
        assertEquals(Long.valueOf(10L), dto.groupId());
        assertEquals(Long.valueOf(1L), dto.createdByUserId());
        assertEquals(EventType.IN_PRESENCE_SESSION, dto.type());
        assertEquals("Ripasso SQL", dto.title());
        assertEquals("JOIN e query", dto.description());
        assertEquals("Biblioteca", dto.location());
        assertEquals(Integer.valueOf(3), dto.participantLimit());
        assertNotNull(dto.scheduledStartAt());
        assertNotNull(dto.scheduledEndAt());
        assertNotNull(dto.createdAt());
        assertNotNull(dto.updatedAt());
    }

    @Test
    void mapsParticipantToResponse() {
        GroupCalendarEvent event = CalendarTestData.event(EventType.IN_PRESENCE_SESSION);
        User user = CalendarTestData.user(2L);
        GroupEventParticipant participation = CalendarTestData.participant(event, user);
        ParticipantResponse dto = ParticipantResponse.from(participation);
        assertEquals(Long.valueOf(20L), dto.eventId());
        assertEquals(Long.valueOf(2L), dto.userId());
        assertEquals("Mario", dto.firstName());
        assertEquals("Rossi", dto.lastName());
        assertEquals(participation.getJoinedAt(), dto.joinedAt());
    }
}
