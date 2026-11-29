package it.domrita.meevy.calendar.strategy;

import it.domrita.meevy.calendar.CalendarTestData;
import it.domrita.meevy.calendar.dto.EventRequest;
import it.domrita.meevy.calendar.model.GroupCalendarEvent;
import it.domrita.meevy.calendar.model.GroupEventParticipant;
import it.domrita.meevy.calendar.repository.EventRepository;
import it.domrita.meevy.calendar.repository.ParticipantRepository;
import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.user.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CreationStrategyTest {

    @Mock private EventRepository eventRepository;
    @Mock private ParticipantRepository participantRepository;

    private EventCreationStrategy informational;
    private PresenceCreationStrategy presence;
    private StudyGroup group;
    private User creator;

    @BeforeEach
    void setUp() {
        informational = new EventCreationStrategy(eventRepository);
        presence = new PresenceCreationStrategy(eventRepository, participantRepository);
        group = CalendarTestData.group();
        creator = CalendarTestData.user(CalendarTestData.CREATOR_ID);
    }

    private EventRequest request(EventType type, String location, Integer limit) {
        return new EventRequest(type, "Ripasso SQL", "JOIN e query", location,
                Instant.now().plusSeconds(3600), Instant.now().plusSeconds(7200), limit);
    }

    @Test
    void informationalEventDoesNotCreateParticipants() {
        when(eventRepository.save(any(GroupCalendarEvent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        GroupCalendarEvent created = informational.create(group, creator,
                request(EventType.EVENT, null, null));

        assertEquals(EventType.EVENT, informational.type());
        assertEquals(EventType.EVENT, created.getType());
        assertNull(created.getParticipantLimit());
        verify(eventRepository).save(created);
        verifyNoInteractions(participantRepository);
    }

    @Test
    void informationalEventRejectsWrongTypeAndParticipantLimit() {
        assertThrows(IllegalArgumentException.class, () -> informational.create(group, creator,
                request(EventType.IN_PRESENCE_SESSION, "Aula", 3)));
        assertThrows(IllegalArgumentException.class, () -> informational.create(group, creator,
                request(EventType.EVENT, null, 2)));
        verifyNoInteractions(eventRepository, participantRepository);
    }

    @Test
    void presencePersistsEventBeforeAutoEnrollment() {
        when(eventRepository.saveAndFlush(any(GroupCalendarEvent.class)))
                .thenAnswer(invocation -> {
                    GroupCalendarEvent e = invocation.getArgument(0);
                    ReflectionTestUtils.setField(e, "id", CalendarTestData.EVENT_ID);
                    return e;
                });
        when(participantRepository.save(any(GroupEventParticipant.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        GroupCalendarEvent created = presence.create(group, creator,
                request(EventType.IN_PRESENCE_SESSION, "Biblioteca", 3));

        assertEquals(EventType.IN_PRESENCE_SESSION, presence.type());
        assertEquals("Biblioteca", created.getLocation());
        assertEquals(Integer.valueOf(3), created.getParticipantLimit());

        ArgumentCaptor<GroupEventParticipant> captor =
                ArgumentCaptor.forClass(GroupEventParticipant.class);
        var order = inOrder(eventRepository, participantRepository);
        order.verify(eventRepository).saveAndFlush(created);
        order.verify(participantRepository).save(captor.capture());
        assertSame(creator, captor.getValue().getUser());
        assertSame(created, captor.getValue().getEvent());
        assertTrue(captor.getValue().isJoined());
    }

    @Test
    void presenceRejectsWrongType() {
        assertThrows(IllegalArgumentException.class, () -> presence.create(group, creator,
                request(EventType.EVENT, null, null)));
        verifyNoInteractions(eventRepository, participantRepository);
    }

    @Test
    void presenceRejectsMissingLocationAndInvalidLimit() {
        assertThrows(IllegalArgumentException.class, () -> presence.create(group, creator,
                request(EventType.IN_PRESENCE_SESSION, null, 2)));
        assertThrows(IllegalArgumentException.class, () -> presence.create(group, creator,
                request(EventType.IN_PRESENCE_SESSION, "Biblioteca", 0)));
        verifyNoInteractions(eventRepository, participantRepository);
    }

    @Test
    void presenceRejectsAlreadyFinishedSession() {
        EventRequest expired = new EventRequest(EventType.IN_PRESENCE_SESSION,
                "Studio", null, "Biblioteca", Instant.now().minusSeconds(7200),
                Instant.now().minusSeconds(3600), 2);

        assertThrows(IllegalArgumentException.class,
                () -> presence.create(group, creator, expired));
        verifyNoInteractions(eventRepository, participantRepository);
    }

    @Test
    void presenceAllowsStartedButNotFinishedSession() {
        EventRequest ongoing = new EventRequest(EventType.IN_PRESENCE_SESSION,
                "Studio", null, "Biblioteca", Instant.now().minusSeconds(600),
                Instant.now().plusSeconds(3600), 2);
        when(eventRepository.saveAndFlush(any(GroupCalendarEvent.class)))
                .thenAnswer(invocation -> {
                    GroupCalendarEvent e = invocation.getArgument(0);
                    ReflectionTestUtils.setField(e, "id", CalendarTestData.EVENT_ID);
                    return e;
                });

        assertDoesNotThrow(() -> presence.create(group, creator, ongoing));
        verify(participantRepository).save(any(GroupEventParticipant.class));
    }
}
