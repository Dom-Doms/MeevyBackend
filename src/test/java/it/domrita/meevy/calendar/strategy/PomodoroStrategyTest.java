
package it.domrita.meevy.calendar.strategy;

import it.domrita.meevy.calendar.CalendarTestData;
import it.domrita.meevy.calendar.dto.EventRequest;
import it.domrita.meevy.calendar.model.GroupCalendarEvent;
import it.domrita.meevy.calendar.model.GroupEventParticipant;
import it.domrita.meevy.calendar.repository.EventRepository;
import it.domrita.meevy.calendar.repository.ParticipantRepository;
import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.calendar.role.PomodoroStatus;
import it.domrita.meevy.calendar.role.StartMode;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.pomodoro.group.model.GroupPomodoro;
import it.domrita.meevy.pomodoro.group.repository.PomodoroRepository;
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
class PomodoroStrategyTest {

    @Mock private EventRepository eventRepository;
    @Mock private PomodoroRepository pomodoroRepository;
    @Mock private ParticipantRepository participantRepository;

    private PomodoroStrategy strategy;
    private StudyGroup group;
    private User creator;

    @BeforeEach
    void setUp() {
        strategy = new PomodoroStrategy(
                eventRepository,
                pomodoroRepository,
                participantRepository
        );

        group = CalendarTestData.group();
        creator = CalendarTestData.user(
                CalendarTestData.CREATOR_ID
        );
    }

    private EventRequest request(
            StartMode mode,
            Instant start
    ) {
        return new EventRequest(
                EventType.POMODORO_SESSION,
                "Studio condiviso",
                "Ripasso per l'esame",
                null,
                start,
                null,
                3,
                60,
                20,
                2,
                mode
        );
    }

    /*
     * Simula il salvataggio JPA assegnando un ID.
     * Serve perché il partecipante richiede un evento persistito.
     */
    private void mockSave() {
        when(eventRepository.saveAndFlush(
                any(GroupCalendarEvent.class)
        )).thenAnswer(invocation -> {

            GroupCalendarEvent event =
                    invocation.getArgument(0);

            ReflectionTestUtils.setField(
                    event,
                    "id",
                    CalendarTestData.EVENT_ID
            );

            return event;
        });
    }

    @Test
    void createsNow() {
        mockSave();

        Instant before = Instant.now();

        GroupCalendarEvent event = strategy.create(
                group,
                creator,
                request(StartMode.NOW, null)
        );

        Instant after = Instant.now();

        assertEquals(
                EventType.POMODORO_SESSION,
                event.getType()
        );

        assertFalse(event.getScheduledStartAt().isBefore(before));
        assertFalse(event.getScheduledStartAt().isAfter(after));

        // Due cicli da 60 secondi di studio e 20 di pausa.
        assertEquals(
                event.getScheduledStartAt().plusSeconds(160),
                event.getScheduledEndAt()
        );

        ArgumentCaptor<GroupPomodoro> captor =
                ArgumentCaptor.forClass(GroupPomodoro.class);

        verify(pomodoroRepository).save(captor.capture());

        GroupPomodoro pomodoro = captor.getValue();

        assertEquals(PomodoroStatus.RUNNING, pomodoro.getStatus());
        assertEquals(StartMode.NOW, pomodoro.getStartMode());
        assertEquals(event.getScheduledStartAt(), pomodoro.getStartedAt());
        assertSame(event, pomodoro.getEvent());

        verify(participantRepository).save(
                any(GroupEventParticipant.class)
        );
    }

    @Test
    void createsScheduled() {
        mockSave();

        Instant start = Instant.now().plusSeconds(3600);

        GroupCalendarEvent event = strategy.create(
                group,
                creator,
                request(StartMode.SCHEDULED, start)
        );

        assertEquals(start, event.getScheduledStartAt());
        assertEquals(start.plusSeconds(160), event.getScheduledEndAt());

        ArgumentCaptor<GroupPomodoro> captor =
                ArgumentCaptor.forClass(GroupPomodoro.class);

        verify(pomodoroRepository).save(captor.capture());

        GroupPomodoro pomodoro = captor.getValue();

        assertEquals(PomodoroStatus.READY, pomodoro.getStatus());
        assertNull(pomodoro.getStartedAt());
        assertEquals(StartMode.SCHEDULED, pomodoro.getStartMode());
    }

    @Test
    void joinsCreator() {
        mockSave();

        GroupCalendarEvent event = strategy.create(
                group,
                creator,
                request(StartMode.NOW, null)
        );

        ArgumentCaptor<GroupEventParticipant> captor =
                ArgumentCaptor.forClass(GroupEventParticipant.class);

        verify(participantRepository).save(captor.capture());

        GroupEventParticipant participant = captor.getValue();

        assertSame(event, participant.getEvent());
        assertSame(creator, participant.getUser());
        assertTrue(participant.isJoined());
    }

    @Test
    void rejectsPastStart() {
        EventRequest request = request(
                StartMode.SCHEDULED,
                Instant.now().minusSeconds(60)
        );

        assertThrows(IllegalArgumentException.class,
                () -> strategy.create(group, creator, request));

        verifyNoInteractions(
                eventRepository,
                pomodoroRepository,
                participantRepository
        );
    }

    @Test
    void rejectsMissingStart() {
        assertThrows(IllegalArgumentException.class,
                () -> strategy.create(
                        group,
                        creator,
                        request(StartMode.SCHEDULED, null)
                ));
    }

    @Test
    void rejectsInvalidSettings() {
        EventRequest request = new EventRequest(
                EventType.POMODORO_SESSION,
                "Studio",
                null,
                null,
                null,
                null,
                3,
                0,
                20,
                2,
                StartMode.NOW
        );

        assertThrows(IllegalArgumentException.class,
                () -> strategy.create(group, creator, request));

        verifyNoInteractions(eventRepository);
    }

    @Test
    void rejectsInvalidDates() {
        EventRequest request = new EventRequest(
                EventType.POMODORO_SESSION,
                "Studio",
                null,
                null,
                null,
                Instant.now().plusSeconds(160),
                3,
                60,
                20,
                2,
                StartMode.NOW
        );

        // La fine prevista deve essere calcolata dal backend.
        assertThrows(IllegalArgumentException.class,
                () -> strategy.create(group, creator, request));
    }

    @Test
    void rejectsWrongType() {
        EventRequest request = new EventRequest(
                EventType.IN_PRESENCE_SESSION,
                "Studio",
                null,
                null,
                null,
                null,
                3,
                60,
                20,
                2,
                StartMode.NOW
        );

        assertThrows(IllegalArgumentException.class,
                () -> strategy.create(group, creator, request));
    }
}
