
package it.domrita.meevy.calendar.service;

import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.calendar.CalendarTestData;
import it.domrita.meevy.calendar.dto.*;
import it.domrita.meevy.calendar.exception.EventNotFoundException;
import it.domrita.meevy.calendar.model.GroupCalendarEvent;
import it.domrita.meevy.calendar.repository.EventRepository;
import it.domrita.meevy.calendar.repository.ParticipantRepository;
import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.calendar.role.ParticipantStatus;
import it.domrita.meevy.calendar.strategy.CreationStrategy;
import it.domrita.meevy.group.exception.GroupAccessDeniedException;
import it.domrita.meevy.group.exception.GroupNotFoundException;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.group.repository.GroupMembershipRepository;
import it.domrita.meevy.group.repository.StudyGroupRepository;
import it.domrita.meevy.group.role.GroupRole;
import it.domrita.meevy.user.model.User;
import it.domrita.meevy.user.repository.UserRepository;
import it.domrita.meevy.pomodoro.group.repository.PomodoroRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import it.domrita.meevy.pomodoro.group.model.GroupPomodoro;
import it.domrita.meevy.pomodoro.group.service.GroupPomodoroService.StateChanged;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static it.domrita.meevy.calendar.CalendarTestData.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

@ExtendWith(MockitoExtension.class)
class CalendarServiceTest {

    @Mock private StudyGroupRepository groupRepository;
    @Mock private GroupMembershipRepository membershipRepository;
    @Mock private EventRepository eventRepository;
    @Mock private UserRepository userRepository;
    @Mock private ParticipantRepository participantRepository;
    @Mock private CurrentUserIdProvider currentUserIdProvider;
    @Mock private CreationStrategy presenceStrategy;
    @Mock private PomodoroRepository pomodoroRepository;
    @Mock private ApplicationEventPublisher eventPublisher;

    private CalendarService service;
    private StudyGroup group;
    private User creator;
    private GroupCalendarEvent presence;

    @BeforeEach
    void setUp() {

        // Registra la Strategy per le sessioni in presenza.
        when(presenceStrategy.type())
                .thenReturn(EventType.IN_PRESENCE_SESSION);

        service = new CalendarService(
                List.of(presenceStrategy),
                groupRepository,
                membershipRepository,
                userRepository,
                currentUserIdProvider,
                participantRepository,
                eventRepository,
                pomodoroRepository,
                eventPublisher
        );

        group = CalendarTestData.group();
        creator = CalendarTestData.user(CREATOR_ID);

        presence = CalendarTestData.event(
                EventType.IN_PRESENCE_SESSION,
                creator
        );
    }

    private void allow(GroupRole role, boolean write) {

        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(CREATOR_ID);

        if (write) {
            when(groupRepository.findByIdForUpdate(GROUP_ID))
                    .thenReturn(Optional.of(group));
        }

        when(membershipRepository.findByGroup_IdAndUser_Id(
                GROUP_ID, CREATOR_ID
        )).thenReturn(Optional.of(
                CalendarTestData.membership(group, creator, role)
        ));
    }

    private EventRequest request(EventType type) {

        Instant start = Instant.now().plusSeconds(3600);

        return new EventRequest(
                type,
                "Ripasso SQL",
                "Preparazione esame",
                type == EventType.IN_PRESENCE_SESSION
                        ? "Biblioteca" : null,
                start,
                start.plusSeconds(3600),
                3
        );
    }

    private EventUpdateRequest update(
            String title,
            Instant end,
            Integer limit
    ) {

        return new EventUpdateRequest(
                title,
                "Descrizione aggiornata",
                "Biblioteca",
                Instant.now().plusSeconds(1200),
                end,
                limit
        );
    }

    private void lock(GroupCalendarEvent event) {

        when(eventRepository.findByIdForUpdate(GROUP_ID, EVENT_ID))
                .thenReturn(Optional.of(event));
    }

    private void assertStatus(int status, Runnable action) {

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                action::run
        );

        assertEquals(status, ex.getStatusCode().value());
    }


    // ==================== CREAZIONE ====================

    @Test
    void rejectsNullType() {

        assertStatus(400, () -> service.create(GROUP_ID, null));

        EventRequest request = new EventRequest(
                null,
                "Studio",
                null,
                null,
                Instant.now(),
                Instant.now().plusSeconds(3600),
                3
        );

        assertStatus(400, () -> service.create(GROUP_ID, request));

        verifyNoInteractions(groupRepository);
    }

    @Test
    void createsPresence() {

        allow(GroupRole.MEMBER, true);

        when(userRepository.findById(CREATOR_ID))
                .thenReturn(Optional.of(creator));

        EventRequest request = request(
                EventType.IN_PRESENCE_SESSION
        );

        when(presenceStrategy.create(group, creator, request))
                .thenReturn(presence);

        GroupCalendarEvent result = service.create(
                GROUP_ID, request
        );

        assertSame(presence, result);

        verify(presenceStrategy).create(group, creator, request);
    }

    @Test
    void rejectsPomodoro() {

        allow(GroupRole.MEMBER, true);

        when(userRepository.findById(CREATOR_ID))
                .thenReturn(Optional.of(creator));

        // In questo test è registrata soltanto la Strategy Presence.
        assertStatus(400, () -> service.create(
                GROUP_ID,
                request(EventType.POMODORO_SESSION)
        ));

        verify(presenceStrategy, never())
                .create(any(), any(), any());
    }

    @Test
    void rejectsBadInput() {

        allow(GroupRole.MEMBER, true);

        when(userRepository.findById(CREATOR_ID))
                .thenReturn(Optional.of(creator));

        EventRequest request = request(
                EventType.IN_PRESENCE_SESSION
        );

        when(presenceStrategy.create(group, creator, request))
                .thenThrow(new IllegalArgumentException(
                        "Dati non validi"
                ));

        assertStatus(400, () -> service.create(
                GROUP_ID, request
        ));
    }

    @Test
    void rejectsMissingGroup() {

        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(CREATOR_ID);

        when(groupRepository.findByIdForUpdate(GROUP_ID))
                .thenReturn(Optional.empty());

        assertThrows(GroupNotFoundException.class, () ->
                service.create(
                        GROUP_ID,
                        request(EventType.IN_PRESENCE_SESSION)
                )
        );

        verifyNoInteractions(userRepository);
    }

    @Test
    void rejectsOutsider() {

        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(CREATOR_ID);

        when(groupRepository.findByIdForUpdate(GROUP_ID))
                .thenReturn(Optional.of(group));

        when(membershipRepository.findByGroup_IdAndUser_Id(
                GROUP_ID, CREATOR_ID
        )).thenReturn(Optional.empty());

        assertThrows(GroupNotFoundException.class, () ->
                service.create(
                        GROUP_ID,
                        request(EventType.IN_PRESENCE_SESSION)
                )
        );

        verifyNoInteractions(userRepository);
    }

    @Test
    void rejectsMissingUser() {

        allow(GroupRole.MEMBER, true);

        when(userRepository.findById(CREATOR_ID))
                .thenReturn(Optional.empty());

        assertThrows(BadCredentialsException.class, () ->
                service.create(
                        GROUP_ID,
                        request(EventType.IN_PRESENCE_SESSION)
                )
        );
    }


    // ==================== LETTURA ====================

    @Test
    void rejectsBadRange() {

        Instant now = Instant.now();

        assertStatus(400, () ->
                service.getEvents(GROUP_ID, null, now));

        assertStatus(400, () ->
                service.getEvents(GROUP_ID, now, null));

        assertStatus(400, () ->
                service.getEvents(GROUP_ID, now, now));

        assertStatus(400, () ->
                service.getEvents(
                        GROUP_ID,
                        now.plusSeconds(60),
                        now
                ));

        verifyNoInteractions(membershipRepository);
    }

    @Test
    void listsSessions() {

        allow(GroupRole.MEMBER, false);

        GroupCalendarEvent pomodoro = CalendarTestData.event(
                EventType.POMODORO_SESSION
        );

        Instant start = Instant.now();
        Instant end = start.plusSeconds(86400);

        when(eventRepository.findInRange(GROUP_ID, start, end))
                .thenReturn(List.of(presence, pomodoro));

        List<EventResponse> result = service.getEvents(
                GROUP_ID, start, end
        );

        assertEquals(2, result.size());

        assertEquals(
                EventType.IN_PRESENCE_SESSION,
                result.get(0).type()
        );

        assertEquals(
                EventType.POMODORO_SESSION,
                result.get(1).type()
        );
    }

    @Test
    void rejectsListOutsider() {

        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(CREATOR_ID);

        when(membershipRepository.findByGroup_IdAndUser_Id(
                GROUP_ID, CREATOR_ID
        )).thenReturn(Optional.empty());

        assertThrows(GroupNotFoundException.class, () ->
                service.getEvents(
                        GROUP_ID,
                        Instant.now(),
                        Instant.now().plusSeconds(3600)
                )
        );

        verifyNoInteractions(eventRepository);
    }

    @Test
    void getsSession() {

        allow(GroupRole.MEMBER, false);

        when(eventRepository.findByIdAndGroup_IdAndDeletedAtIsNull(
                EVENT_ID, GROUP_ID
        )).thenReturn(Optional.of(presence));

        EventResponse result = service.getEvent(
                GROUP_ID, EVENT_ID
        );

        assertEquals(EVENT_ID, result.id());

        assertEquals(
                EventType.IN_PRESENCE_SESSION,
                result.type()
        );
    }

    @Test
    void rejectsMissingSession() {

        allow(GroupRole.MEMBER, false);

        when(eventRepository.findByIdAndGroup_IdAndDeletedAtIsNull(
                EVENT_ID, GROUP_ID
        )).thenReturn(Optional.empty());

        assertThrows(EventNotFoundException.class, () ->
                service.getEvent(GROUP_ID, EVENT_ID)
        );
    }


    // ==================== MODIFICA ====================

    @Test
    void updatesPresence() {

        allow(GroupRole.MEMBER, true);
        lock(presence);

        when(participantRepository.countByEvent_IdAndStatus(
                EVENT_ID, ParticipantStatus.JOINED
        )).thenReturn(2L);

        EventResponse result = service.updateEvent(
                GROUP_ID,
                EVENT_ID,
                update(
                        "  Modificato  ",
                        Instant.now().plusSeconds(7200),
                        2
                )
        );

        assertEquals("Modificato", result.title());
        assertEquals(2, result.participantLimit());

        verify(eventRepository).flush();
    }

    @Test
    void rejectsSmallLimit() {

        allow(GroupRole.MEMBER, true);
        lock(presence);

        when(participantRepository.countByEvent_IdAndStatus(
                EVENT_ID, ParticipantStatus.JOINED
        )).thenReturn(3L);

        assertStatus(409, () -> service.updateEvent(
                GROUP_ID,
                EVENT_ID,
                update(
                        "Studio",
                        Instant.now().plusSeconds(7200),
                        2
                )
        ));

        assertEquals(3, presence.getParticipantLimit());

        verify(eventRepository, never()).flush();
    }

    @Test
    void rejectsPastEnd() {

        allow(GroupRole.MEMBER, true);
        lock(presence);

        EventUpdateRequest request = new EventUpdateRequest(
                "Studio",
                null,
                "Biblioteca",
                Instant.now().minusSeconds(7200),
                Instant.now().minusSeconds(3600),
                3
        );

        assertStatus(409, () ->
                service.updateEvent(GROUP_ID, EVENT_ID, request)
        );

        verify(eventRepository, never()).flush();
    }

    @Test
    void rejectsBlankTitle() {

        allow(GroupRole.MEMBER, true);
        lock(presence);

        assertStatus(400, () -> service.updateEvent(
                GROUP_ID,
                EVENT_ID,
                update(
                        "  ",
                        Instant.now().plusSeconds(7200),
                        null
                )
        ));

        verify(eventRepository, never()).flush();
    }

    @Test
    void rejectsForeignUpdate() {

        allow(GroupRole.OWNER, true);

        GroupCalendarEvent other = CalendarTestData.event(
                EventType.IN_PRESENCE_SESSION,
                CalendarTestData.user(MEMBER_ID)
        );

        lock(other);

        assertThrows(GroupAccessDeniedException.class, () ->
                service.updateEvent(
                        GROUP_ID,
                        EVENT_ID,
                        update(
                                "Studio",
                                Instant.now().plusSeconds(7200),
                                3
                        )
                )
        );
    }

    @Test
    void rejectsPomodoroUpdate() {

        allow(GroupRole.OWNER, true);

        lock(CalendarTestData.event(
                EventType.POMODORO_SESSION,
                creator
        ));

        assertStatus(409, () -> service.updateEvent(
                GROUP_ID,
                EVENT_ID,
                update(
                        "Studio",
                        Instant.now().plusSeconds(7200),
                        3
                )
        ));
    }


    // ==================== ELIMINAZIONE ====================

    @Test
    void deletesOwnSession() {

        allow(GroupRole.MEMBER, true);
        lock(presence);

        service.deleteEvent(GROUP_ID, EVENT_ID);

        assertTrue(presence.isDeleted());
        assertNotNull(presence.getDeletedAt());
    }

    @Test
    void ownerDeletesOther() {

        allow(GroupRole.OWNER, true);

        GroupCalendarEvent other = CalendarTestData.event(
                EventType.IN_PRESENCE_SESSION,
                CalendarTestData.user(MEMBER_ID)
        );

        lock(other);

        service.deleteEvent(GROUP_ID, EVENT_ID);

        assertTrue(other.isDeleted());
    }

    @Test
    void moderatorDeletesOther() {

        allow(GroupRole.MODERATOR, true);

        GroupCalendarEvent other = CalendarTestData.event(
                EventType.IN_PRESENCE_SESSION,
                CalendarTestData.user(MEMBER_ID)
        );

        lock(other);

        service.deleteEvent(GROUP_ID, EVENT_ID);

        assertTrue(other.isDeleted());
    }

    @Test
    void rejectsForeignDelete() {

        allow(GroupRole.MEMBER, true);

        GroupCalendarEvent other = CalendarTestData.event(
                EventType.IN_PRESENCE_SESSION,
                CalendarTestData.user(MEMBER_ID)
        );

        lock(other);

        assertThrows(GroupAccessDeniedException.class, () ->
                service.deleteEvent(GROUP_ID, EVENT_ID)
        );

        assertFalse(other.isDeleted());
    }

    @Test
    void deletesPomodoro() {

        allow(GroupRole.OWNER, true);

        GroupCalendarEvent event = CalendarTestData.event(
                EventType.POMODORO_SESSION,
                creator
        );

        lock(event);

        GroupPomodoro pomodoro = mock(GroupPomodoro.class);

        when(pomodoroRepository.findByIdForUpdate(GROUP_ID, EVENT_ID))
                .thenReturn(Optional.of(pomodoro));

        when(pomodoro.isActive()).thenReturn(true);

        service.deleteEvent(GROUP_ID, EVENT_ID);

        assertTrue(event.isDeleted());

        verify(pomodoro).checkExpiration(any(Instant.class));
        verify(pomodoro).cancel(any(Instant.class));

        verify(eventPublisher).publishEvent(
                any(StateChanged.class)
        );
    }

    @Test
    void rejectsMissingDelete() {

        allow(GroupRole.OWNER, true);

        when(eventRepository.findByIdForUpdate(
                GROUP_ID, EVENT_ID
        )).thenReturn(Optional.empty());

        assertThrows(EventNotFoundException.class, () ->
                service.deleteEvent(GROUP_ID, EVENT_ID)
        );
    }

    @Test
    void rejectsDeletedSession() {

        allow(GroupRole.OWNER, true);

        presence.delete(Instant.now());
        lock(presence);

        assertThrows(EventNotFoundException.class, () ->
                service.deleteEvent(GROUP_ID, EVENT_ID)
        );
    }


    // ==================== STRATEGY ====================

    @Test
    void rejectsDuplicateStrategies() {

        CreationStrategy duplicate = mock(CreationStrategy.class);

        when(duplicate.type())
                .thenReturn(EventType.IN_PRESENCE_SESSION);

        assertThrows(IllegalStateException.class, () ->
                new CalendarService(
                        List.of(presenceStrategy, duplicate),
                        groupRepository,
                        membershipRepository,
                        userRepository,
                        currentUserIdProvider,
                        participantRepository,
                        eventRepository,
                        pomodoroRepository,
                        eventPublisher
                )
        );
    }
}
