package it.domrita.meevy.calendar.service;

import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.calendar.CalendarTestData;
import it.domrita.meevy.calendar.dto.EventRequest;
import it.domrita.meevy.calendar.dto.EventResponse;
import it.domrita.meevy.calendar.dto.EventUpdateRequest;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static it.domrita.meevy.calendar.CalendarTestData.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CalendarServiceTest {

    @Mock private StudyGroupRepository groupRepository;
    @Mock private GroupMembershipRepository membershipRepository;
    @Mock private EventRepository eventRepository;
    @Mock private UserRepository userRepository;
    @Mock private ParticipantRepository participantRepository;
    @Mock private CurrentUserIdProvider currentUserIdProvider;
    @Mock private CreationStrategy eventStrategy;
    @Mock private CreationStrategy presenceStrategy;

    private CalendarService service;
    private StudyGroup group;
    private User creator;
    private GroupCalendarEvent presence;
    private GroupCalendarEvent generic;

    @BeforeEach
    void setUp() {
        when(eventStrategy.type()).thenReturn(EventType.EVENT);
        when(presenceStrategy.type()).thenReturn(EventType.IN_PRESENCE_SESSION);
        service = new CalendarService(List.of(eventStrategy, presenceStrategy),
                groupRepository, membershipRepository, userRepository,
                currentUserIdProvider, participantRepository, eventRepository);
        group = CalendarTestData.group();
        creator = CalendarTestData.user(CREATOR_ID);
        presence = CalendarTestData.event(EventType.IN_PRESENCE_SESSION, creator);
        generic = CalendarTestData.event(EventType.EVENT, creator);
    }

    private void access(GroupRole role, boolean write) {
        when(currentUserIdProvider.getCurrentUserId()).thenReturn(CREATOR_ID);
        if (write) {
            when(groupRepository.findByIdForUpdate(GROUP_ID)).thenReturn(Optional.of(group));
        }
        when(membershipRepository.findByGroup_IdAndUser_Id(GROUP_ID, CREATOR_ID))
                .thenReturn(Optional.of(CalendarTestData.membership(group, creator, role)));
    }

    private EventRequest request(EventType type) {
        return new EventRequest(type, "Studio", null,
                type == EventType.IN_PRESENCE_SESSION ? "Aula" : null,
                Instant.now().plusSeconds(3600), Instant.now().plusSeconds(7200),
                type == EventType.EVENT ? null : 4);
    }

    private EventUpdateRequest update(Instant end, Integer limit) {
        return new EventUpdateRequest("  Titolo modificato ", "Aggiornato", "Biblioteca",
                Instant.now().plusSeconds(1200), end, limit);
    }

    private void lockEvent(GroupCalendarEvent event) {
        when(eventRepository.findByIdForUpdate(GROUP_ID, EVENT_ID)).thenReturn(Optional.of(event));
    }

    private void assertHttp(int expectedStatus, Runnable action) {
        assertEquals(expectedStatus,
                assertThrows(ResponseStatusException.class, action::run).getStatusCode().value());
    }

    @Test
    void rejectsNullRequestOrMissingType() {
        assertHttp(400, () -> service.create(GROUP_ID, null));
        assertHttp(400, () -> service.create(GROUP_ID,
                new EventRequest(null, "Titolo", null, null,
                        Instant.now(), Instant.now().plusSeconds(10), null)));
        verifyNoInteractions(groupRepository);
    }

    @Test
    void createsEventWithMatchingStrategy() {
        access(GroupRole.MEMBER, true);
        when(userRepository.findById(CREATOR_ID)).thenReturn(Optional.of(creator));
        EventRequest request = request(EventType.EVENT);
        when(eventStrategy.create(group, creator, request)).thenReturn(generic);

        assertSame(generic, service.create(GROUP_ID, request));
        verify(eventStrategy).create(group, creator, request);
        verifyNoInteractions(participantRepository);
    }

    @Test
    void createsPresenceWithItsOwnStrategy() {
        access(GroupRole.MEMBER, true);
        when(userRepository.findById(CREATOR_ID)).thenReturn(Optional.of(creator));
        EventRequest request = request(EventType.IN_PRESENCE_SESSION);
        when(presenceStrategy.create(group, creator, request)).thenReturn(presence);

        assertSame(presence, service.create(GROUP_ID, request));
        verify(presenceStrategy).create(group, creator, request);
    }

    @Test
    void rejectsUnknownStrategyWithoutCreatingAnything() {
        access(GroupRole.MEMBER, true);
        when(userRepository.findById(CREATOR_ID)).thenReturn(Optional.of(creator));
        assertHttp(400, () -> service.create(GROUP_ID, request(EventType.POMODORO_SESSION)));
        verify(eventStrategy, never()).create(any(), any(), any());
    }

    @Test
    void wrapsValidationErrorsFromStrategy() {
        access(GroupRole.MEMBER, true);
        when(userRepository.findById(CREATOR_ID)).thenReturn(Optional.of(creator));
        EventRequest request = request(EventType.EVENT);
        when(eventStrategy.create(group, creator, request))
                .thenThrow(new IllegalArgumentException("Titolo non valido"));
        assertHttp(400, () -> service.create(GROUP_ID, request));
    }

    @Test
    void creationRequiresExistingGroupAndMembership() {
        when(currentUserIdProvider.getCurrentUserId()).thenReturn(CREATOR_ID);
        when(groupRepository.findByIdForUpdate(GROUP_ID)).thenReturn(Optional.empty());
        assertThrows(GroupNotFoundException.class,
                () -> service.create(GROUP_ID, request(EventType.EVENT)));
        verifyNoInteractions(userRepository);
    }

    @Test
    void creationRejectsOutsider() {
        when(currentUserIdProvider.getCurrentUserId()).thenReturn(CREATOR_ID);
        when(groupRepository.findByIdForUpdate(GROUP_ID)).thenReturn(Optional.of(group));
        when(membershipRepository.findByGroup_IdAndUser_Id(GROUP_ID, CREATOR_ID))
                .thenReturn(Optional.empty());
        assertThrows(GroupNotFoundException.class,
                () -> service.create(GROUP_ID, request(EventType.EVENT)));
        verifyNoInteractions(userRepository);
    }

    @Test
    void creationRejectsMissingAuthenticatedUser() {
        access(GroupRole.MEMBER, true);
        when(userRepository.findById(CREATOR_ID)).thenReturn(Optional.empty());
        assertThrows(BadCredentialsException.class,
                () -> service.create(GROUP_ID, request(EventType.EVENT)));
    }

    @Test
    void rejectsInvalidCalendarIntervals() {
        Instant now = Instant.now();
        assertHttp(400, () -> service.getEvents(GROUP_ID, null, now));
        assertHttp(400, () -> service.getEvents(GROUP_ID, now, null));
        assertHttp(400, () -> service.getEvents(GROUP_ID, now, now));
        assertHttp(400, () -> service.getEvents(GROUP_ID, now.plusSeconds(1), now));
        verifyNoInteractions(membershipRepository);
    }

    @Test
    void listsEventsOnlyForGroupMembers() {
        access(GroupRole.MEMBER, false);
        Instant start = Instant.now();
        Instant end = start.plusSeconds(86400);
        when(eventRepository.findInRange(GROUP_ID, start, end)).thenReturn(List.of(generic, presence));
        List<EventResponse> found = service.getEvents(GROUP_ID, start, end);
        assertEquals(2, found.size());
        assertEquals(EventType.EVENT, found.get(0).type());
        assertEquals(EventType.IN_PRESENCE_SESSION, found.get(1).type());
    }

    @Test
    void outsiderCannotListEvents() {
        when(currentUserIdProvider.getCurrentUserId()).thenReturn(CREATOR_ID);
        when(membershipRepository.findByGroup_IdAndUser_Id(GROUP_ID, CREATOR_ID))
                .thenReturn(Optional.empty());
        assertThrows(GroupNotFoundException.class,
                () -> service.getEvents(GROUP_ID, Instant.now(), Instant.now().plusSeconds(60)));
        verifyNoInteractions(eventRepository);
    }

    @Test
    void getsEventOrReturnsNotFound() {
        access(GroupRole.MEMBER, false);
        when(eventRepository.findByIdAndGroup_IdAndDeletedAtIsNull(EVENT_ID, GROUP_ID))
                .thenReturn(Optional.of(generic), Optional.empty());
        assertEquals(Long.valueOf(EVENT_ID), service.getEvent(GROUP_ID, EVENT_ID).id());
        assertThrows(EventNotFoundException.class, () -> service.getEvent(GROUP_ID, EVENT_ID));
    }

    @Test
    void creatorCanUpdatePresenceDetailsAndCapacity() {
        access(GroupRole.MEMBER, true);
        lockEvent(presence);
        when(participantRepository.countByEvent_IdAndStatus(EVENT_ID, ParticipantStatus.JOINED))
                .thenReturn(2L);
        EventResponse updated = service.updateEvent(GROUP_ID, EVENT_ID,
                update(Instant.now().plusSeconds(3600), 2));
        assertEquals("Titolo modificato", updated.title());
        assertEquals(Integer.valueOf(2), updated.participantLimit());
        verify(eventRepository).flush();
    }

    @Test
    void creatorCanUpdateInformationalEvent() {
        access(GroupRole.MEMBER, true);
        lockEvent(generic);
        EventUpdateRequest request = new EventUpdateRequest("Conferenza", null, null,
                Instant.now().plusSeconds(100), Instant.now().plusSeconds(200), null);
        assertEquals("Conferenza", service.updateEvent(GROUP_ID, EVENT_ID, request).title());
        verifyNoInteractions(participantRepository);
    }

    @Test
    void cannotLowerLimitBelowActiveParticipants() {
        access(GroupRole.MEMBER, true);
        lockEvent(presence);
        when(participantRepository.countByEvent_IdAndStatus(EVENT_ID, ParticipantStatus.JOINED))
                .thenReturn(3L);
        assertHttp(409, () -> service.updateEvent(GROUP_ID, EVENT_ID,
                update(Instant.now().plusSeconds(3600), 2)));
        assertEquals(Integer.valueOf(3), presence.getParticipantLimit());
        verify(eventRepository, never()).flush();
    }

    @Test
    void invalidEntityUpdateReturnsBadRequestAndDoesNotFlush() {
        access(GroupRole.MEMBER, true);
        lockEvent(generic);
        EventUpdateRequest invalid = new EventUpdateRequest(" ", null, null,
                Instant.now().plusSeconds(100), Instant.now().plusSeconds(200), null);
        assertHttp(400, () -> service.updateEvent(GROUP_ID, EVENT_ID, invalid));
        verify(eventRepository, never()).flush();
    }

    @Test
    void rejectsSettingPresenceEndTimeInPast() {
        access(GroupRole.MEMBER, true);
        lockEvent(presence);
        assertHttp(409, () -> service.updateEvent(GROUP_ID, EVENT_ID,
                new EventUpdateRequest("Studio", null, "Aula",
                        Instant.now().minusSeconds(7200), Instant.now().minusSeconds(3600), 3)));
        verify(eventRepository, never()).flush();
    }

    @Test
    void cannotUpdateAnotherCreatorsEvent() {
        access(GroupRole.OWNER, true);
        GroupCalendarEvent other = CalendarTestData.event(EventType.EVENT, CalendarTestData.user(MEMBER_ID));
        lockEvent(other);
        assertThrows(GroupAccessDeniedException.class, () -> service.updateEvent(GROUP_ID,
                EVENT_ID, update(Instant.now().plusSeconds(3600), null)));
    }

    @Test
    void pomodoroCannotBeChangedFromCalendarModule() {
        access(GroupRole.OWNER, true);
        lockEvent(CalendarTestData.event(EventType.POMODORO_SESSION, creator));
        assertHttp(409, () -> service.updateEvent(GROUP_ID, EVENT_ID,
                update(Instant.now().plusSeconds(3600), 3)));
    }

    @Test
    void deletingEventMarksItDeleted() {
        access(GroupRole.MEMBER, true);
        lockEvent(generic);
        service.deleteEvent(GROUP_ID, EVENT_ID);
        assertTrue(generic.isDeleted());
        assertNotNull(generic.getDeletedAt());
    }

    @Test
    void ownerAndModeratorCanDeleteOthersEvents() {
        GroupCalendarEvent other = CalendarTestData.event(EventType.IN_PRESENCE_SESSION,
                CalendarTestData.user(MEMBER_ID));
        access(GroupRole.OWNER, true);
        lockEvent(other);
        service.deleteEvent(GROUP_ID, EVENT_ID);
        assertTrue(other.isDeleted());
    }

    @Test
    void moderatorCanDeleteAnotherMembersEvent() {
        access(GroupRole.MODERATOR, true);
        GroupCalendarEvent other = CalendarTestData.event(EventType.EVENT,
                CalendarTestData.user(MEMBER_ID));
        lockEvent(other);
        service.deleteEvent(GROUP_ID, EVENT_ID);
        assertTrue(other.isDeleted());
    }

    @Test
    void memberCannotDeleteOthersEvent() {
        access(GroupRole.MEMBER, true);
        GroupCalendarEvent other = CalendarTestData.event(EventType.EVENT,
                CalendarTestData.user(MEMBER_ID));
        lockEvent(other);
        assertThrows(GroupAccessDeniedException.class,
                () -> service.deleteEvent(GROUP_ID, EVENT_ID));
        assertFalse(other.isDeleted());
    }

    @Test
    void cannotDeletePomodoroOrMissingEvent() {
        access(GroupRole.OWNER, true);
        lockEvent(CalendarTestData.event(EventType.POMODORO_SESSION, creator));
        assertHttp(409, () -> service.deleteEvent(GROUP_ID, EVENT_ID));
    }

    @Test
    void rejectsMissingEventForMutation() {
        access(GroupRole.OWNER, true);
        when(eventRepository.findByIdForUpdate(GROUP_ID, EVENT_ID)).thenReturn(Optional.empty());
        assertThrows(EventNotFoundException.class,
                () -> service.deleteEvent(GROUP_ID, EVENT_ID));
    }

    @Test
    void alreadyDeletedEventIsNotEditable() {
        access(GroupRole.OWNER, true);
        generic.delete(Instant.now());
        lockEvent(generic);
        assertThrows(EventNotFoundException.class,
                () -> service.deleteEvent(GROUP_ID, EVENT_ID));
    }

    @Test
    void rejectsDuplicateStrategyRegistrations() {
        CreationStrategy duplicate = mock(CreationStrategy.class);
        when(duplicate.type()).thenReturn(EventType.EVENT);
        assertThrows(IllegalStateException.class, () -> new CalendarService(
                List.of(eventStrategy, duplicate), groupRepository, membershipRepository,
                userRepository, currentUserIdProvider, participantRepository, eventRepository));
    }
}
