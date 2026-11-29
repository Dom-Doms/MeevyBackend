package it.domrita.meevy.calendar;

import it.domrita.meevy.calendar.model.GroupCalendarEvent;
import it.domrita.meevy.calendar.model.GroupEventParticipant;
import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.group.model.GroupMembership;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.group.role.GroupRole;
import it.domrita.meevy.user.model.User;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;

// Oggetti validi condivisi dai test: nessun database richiesto.
public final class CalendarTestData {

    public static final long GROUP_ID = 10L;
    public static final long EVENT_ID = 20L;
    public static final long CREATOR_ID = 1L;
    public static final long MEMBER_ID = 2L;

    private CalendarTestData() {
    }

    public static StudyGroup group() {
        StudyGroup group = new StudyGroup("Basi di Dati", "Preparazione esame");
        ReflectionTestUtils.setField(group, "id", GROUP_ID);
        return group;
    }

    public static User user(long id) {
        User user = new User("calendar-" + id + "@example.com", "hash", "Mario", "Rossi");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    public static GroupMembership membership(StudyGroup group, User user, GroupRole role) {
        return new GroupMembership(group, user, role);
    }

    public static GroupCalendarEvent event(EventType type) {
        return event(type, user(CREATOR_ID));
    }

    public static GroupCalendarEvent event(EventType type, User creator) {
        return event(type, creator, Instant.now().plusSeconds(3600), Instant.now().plusSeconds(7200));
    }

    public static GroupCalendarEvent event(EventType type, User creator, Instant start, Instant end) {
        String location = type == EventType.IN_PRESENCE_SESSION ? "Biblioteca" : null;
        Integer limit = type == EventType.EVENT ? null : 3;

        GroupCalendarEvent event = new GroupCalendarEvent(
                group(), creator, type, "Ripasso SQL", "JOIN e query", location, start, end, limit
        );
        ReflectionTestUtils.setField(event, "id", EVENT_ID);
        ReflectionTestUtils.setField(event, "createdAt", Instant.parse("2026-11-28T10:00:00Z"));
        ReflectionTestUtils.setField(event, "updatedAt", Instant.parse("2026-11-28T10:00:00Z"));
        return event;
    }

    public static GroupEventParticipant participant(GroupCalendarEvent event, User user) {
        return new GroupEventParticipant(event, user, Instant.now().minusSeconds(60));
    }
}
