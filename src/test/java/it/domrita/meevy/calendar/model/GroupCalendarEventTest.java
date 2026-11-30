package it.domrita.meevy.calendar.model;

import it.domrita.meevy.calendar.CalendarTestData;
import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.user.model.User;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class GroupCalendarEventTest {

    private final StudyGroup group = CalendarTestData.group();
    private final User creator = CalendarTestData.user(CalendarTestData.CREATOR_ID);
    private final Instant start = Instant.parse("2027-01-10T15:00:00Z");
    private final Instant end = start.plusSeconds(3600);

    private GroupCalendarEvent create(EventType type, String title, String description,
                                      String location, Instant begins, Instant finishes, Integer limit) {
        return new GroupCalendarEvent(group, creator, type, title, description,
                location, begins, finishes, limit);
    }



    @Test
    void createsPresenceWithPlaceAndCapacity() {
        GroupCalendarEvent event = create(EventType.IN_PRESENCE_SESSION,
                "Studio", "Appunti", "  Aula 2  ", start, end, 4);
        assertEquals("Aula 2", event.getLocation());
        assertEquals(Integer.valueOf(4), event.getParticipantLimit());
    }

    @Test
    void createsPomodoroOnlyWithCapacity() {
        GroupCalendarEvent event = create(EventType.POMODORO_SESSION,
                "Focus", null, null, start, end, 3);
        assertEquals(EventType.POMODORO_SESSION, event.getType());
        assertEquals(Integer.valueOf(3), event.getParticipantLimit());
    }





    @Test
    void enforcesFieldsByEventType() {
        assertThrows(IllegalArgumentException.class, () -> create(EventType.IN_PRESENCE_SESSION,
                "Presenza", null, null, start, end, 2));
        assertThrows(IllegalArgumentException.class, () -> create(EventType.IN_PRESENCE_SESSION,
                "Presenza", null, "Aula", start, end, null));
        assertThrows(IllegalArgumentException.class, () -> create(EventType.IN_PRESENCE_SESSION,
                "Presenza", null, "Aula", start, end, 0));
        assertThrows(IllegalArgumentException.class, () -> create(EventType.POMODORO_SESSION,
                "Focus", null, "Aula", start, end, 3));
        assertThrows(IllegalArgumentException.class, () -> create(EventType.POMODORO_SESSION,
                "Focus", null, null, start, end, -1));
    }

    @Test
    void updatesAllowedDetailsButNotEventType() {
        GroupCalendarEvent event = create(EventType.IN_PRESENCE_SESSION,
                "Prima", "a", "Aula", start, end, 4);
        event.updateDetails("  Dopo  ", "b", "  Biblioteca ", start.plusSeconds(60),
                end.plusSeconds(60), 6);
        assertEquals("Dopo", event.getTitle());
        assertEquals("b", event.getDescription());
        assertEquals("Biblioteca", event.getLocation());
        assertEquals(Integer.valueOf(6), event.getParticipantLimit());
        assertEquals(EventType.IN_PRESENCE_SESSION, event.getType());
    }


}
