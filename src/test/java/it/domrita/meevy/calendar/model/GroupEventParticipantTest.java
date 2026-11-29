package it.domrita.meevy.calendar.model;

import it.domrita.meevy.calendar.CalendarTestData;
import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.calendar.role.ParticipantStatus;
import it.domrita.meevy.user.model.User;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class GroupEventParticipantTest {

    private final GroupCalendarEvent event = CalendarTestData.event(EventType.IN_PRESENCE_SESSION);
    private final User user = CalendarTestData.user(CalendarTestData.MEMBER_ID);
    private final Instant joinedAt = Instant.parse("2026-11-28T10:00:00Z");

    private GroupEventParticipant joined() {
        return new GroupEventParticipant(event, user, joinedAt);
    }

    @Test
    void createsCompositeIdAndJoinedStatus() {
        GroupEventParticipant p = joined();
        assertEquals(Long.valueOf(CalendarTestData.EVENT_ID), p.getId().getEventId());
        assertEquals(Long.valueOf(CalendarTestData.MEMBER_ID), p.getId().getUserId());
        assertEquals(new ParticipantId(CalendarTestData.EVENT_ID, CalendarTestData.MEMBER_ID), p.getId());
        assertEquals(ParticipantStatus.JOINED, p.getStatus());
        assertTrue(p.isJoined());
        assertSame(event, p.getEvent());
        assertSame(user, p.getUser());
        assertEquals(joinedAt, p.getJoinedAt());
        assertNull(p.getLeftAt());
    }

    @Test
    void rejectsInformationalEventAndMissingData() {
        assertThrows(IllegalArgumentException.class, () -> new GroupEventParticipant(
                CalendarTestData.event(EventType.EVENT), user, joinedAt));
        assertThrows(NullPointerException.class, () -> new GroupEventParticipant(null, user, joinedAt));
        assertThrows(NullPointerException.class, () -> new GroupEventParticipant(event, null, joinedAt));
        assertThrows(NullPointerException.class, () -> new GroupEventParticipant(event, user, null));
    }

    @Test
    void rejectsEntitiesWithoutDatabaseIds() {
        User unsaved = new User("fresh@example.com", "hash", "Nome", "Cognome");
        assertThrows(IllegalArgumentException.class, () -> new GroupEventParticipant(event, unsaved, joinedAt));
        GroupCalendarEvent unsavedEvent = new GroupCalendarEvent(
                CalendarTestData.group(), user, EventType.IN_PRESENCE_SESSION,
                "Studio", null, "Aula", joinedAt, joinedAt.plusSeconds(3600), 2);
        assertThrows(IllegalArgumentException.class, () -> new GroupEventParticipant(unsavedEvent, user, joinedAt));
    }

    @Test
    void leavingReleasesPlaceAndRecordsTime() {
        GroupEventParticipant p = joined();
        Instant exit = joinedAt.plusSeconds(60);
        p.leave(exit);
        assertEquals(ParticipantStatus.LEFT, p.getStatus());
        assertFalse(p.isJoined());
        assertEquals(exit, p.getLeftAt());
        assertThrows(IllegalStateException.class, () -> p.leave(exit));
        assertThrows(IllegalStateException.class, () -> p.remove(exit));
    }

    @Test
    void removalRecordsPermanentRemovedStatus() {
        GroupEventParticipant p = joined();
        Instant exit = joinedAt.plusSeconds(10);
        p.remove(exit);
        assertEquals(ParticipantStatus.REMOVED, p.getStatus());
        assertEquals(exit, p.getLeftAt());
        assertFalse(p.isJoined());
        // Decisione di dominio: un espulso non torna nella stessa sessione.
        assertThrows(IllegalStateException.class, () -> p.rejoin(exit.plusSeconds(10)));
    }

    @Test
    void rejectsInvalidExitTime() {
        GroupEventParticipant p = joined();
        assertThrows(NullPointerException.class, () -> p.leave(null));
        assertThrows(IllegalArgumentException.class, () -> p.leave(joinedAt.minusSeconds(1)));
        assertTrue(p.isJoined());
        assertThrows(IllegalArgumentException.class, () -> p.remove(joinedAt.minusSeconds(1)));
    }

    @Test
    void voluntarilyLeftParticipantCanRejoin() {
        GroupEventParticipant p = joined();
        p.leave(joinedAt.plusSeconds(10));
        Instant rejoinedAt = joinedAt.plusSeconds(60);
        p.rejoin(rejoinedAt);
        assertEquals(ParticipantStatus.JOINED, p.getStatus());
        assertEquals(rejoinedAt, p.getJoinedAt());
        assertNull(p.getLeftAt());
        assertThrows(IllegalStateException.class, () -> p.rejoin(rejoinedAt));
    }

    @Test
    void rejectsNullRejoinTime() {
        GroupEventParticipant p = joined();
        p.leave(joinedAt.plusSeconds(10));
        assertThrows(NullPointerException.class, () -> p.rejoin(null));
        assertEquals(ParticipantStatus.LEFT, p.getStatus());
    }

    @Test
    void compositeKeyUsesBothIdentifiers() {
        ParticipantId first = new ParticipantId(1L, 2L);
        assertEquals(first, new ParticipantId(1L, 2L));
        assertNotEquals(first, new ParticipantId(2L, 2L));
        assertNotEquals(first, new ParticipantId(1L, 3L));
        assertThrows(NullPointerException.class, () -> new ParticipantId(null, 1L));
        assertThrows(NullPointerException.class, () -> new ParticipantId(1L, null));
    }
}
