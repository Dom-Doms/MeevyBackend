package it.domrita.meevy.calendar.service;

import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.calendar.CalendarTestData;
import it.domrita.meevy.calendar.dto.ParticipantResponse;
import it.domrita.meevy.calendar.exception.EventNotFoundException;
import it.domrita.meevy.calendar.model.GroupCalendarEvent;
import it.domrita.meevy.calendar.model.GroupEventParticipant;
import it.domrita.meevy.calendar.repository.EventRepository;
import it.domrita.meevy.calendar.repository.ParticipantRepository;
import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.calendar.role.ParticipantStatus;
import it.domrita.meevy.group.exception.GroupAccessDeniedException;
import it.domrita.meevy.group.exception.GroupNotFoundException;
import it.domrita.meevy.group.model.GroupMembership;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.group.repository.GroupMembershipRepository;
import it.domrita.meevy.group.repository.StudyGroupRepository;
import it.domrita.meevy.group.role.GroupRole;
import it.domrita.meevy.user.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static it.domrita.meevy.calendar.CalendarTestData.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ParticipantServiceTest {

    @Mock private StudyGroupRepository groupRepository;
    @Mock private GroupMembershipRepository membershipRepository;
    @Mock private EventRepository eventRepository;
    @Mock private ParticipantRepository participantRepository;
    @Mock private CurrentUserIdProvider currentUserIdProvider;

    private ParticipantService service;
    private StudyGroup group;
    private User user;
    private GroupCalendarEvent session;

    @BeforeEach
    void setUp() {
        service = new ParticipantService(groupRepository, membershipRepository,
                eventRepository, participantRepository, currentUserIdProvider);
        group = CalendarTestData.group();
        user = CalendarTestData.user(CREATOR_ID);
        session = CalendarTestData.event(EventType.IN_PRESENCE_SESSION, user);
    }

    private void authorized(GroupRole role) {
        when(currentUserIdProvider.getCurrentUserId()).thenReturn(CREATOR_ID);
        when(groupRepository.findByIdForUpdate(GROUP_ID)).thenReturn(Optional.of(group));
        GroupMembership membership = CalendarTestData.membership(group, user, role);
        when(membershipRepository.findByGroup_IdAndUser_Id(GROUP_ID, CREATOR_ID))
                .thenReturn(Optional.of(membership));
        when(eventRepository.findByIdForUpdate(GROUP_ID, EVENT_ID))
                .thenReturn(Optional.of(session));
    }

    private void readonlyAccess() {
        when(currentUserIdProvider.getCurrentUserId()).thenReturn(CREATOR_ID);
        when(membershipRepository.findByGroup_IdAndUser_Id(GROUP_ID, CREATOR_ID))
                .thenReturn(Optional.of(CalendarTestData.membership(group, user, GroupRole.MEMBER)));
    }

    private void assertHttp(int code, Runnable action) {
        assertEquals(code,
                assertThrows(ResponseStatusException.class, action::run).getStatusCode().value());
    }

    @Test
    void joinsAvailablePresenceSession() {
        authorized(GroupRole.MEMBER);
        when(participantRepository.findByEvent_IdAndUser_Id(EVENT_ID, CREATOR_ID))
                .thenReturn(Optional.empty());
        when(participantRepository.countByEvent_IdAndStatus(EVENT_ID, ParticipantStatus.JOINED))
                .thenReturn(1L);
        when(participantRepository.saveAndFlush(any(GroupEventParticipant.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ParticipantResponse response = service.join(GROUP_ID, EVENT_ID);

        assertEquals(Long.valueOf(EVENT_ID), response.eventId());
        assertEquals(Long.valueOf(CREATOR_ID), response.userId());
        assertEquals("Mario", response.firstName());
        assertNotNull(response.joinedAt());
        verify(participantRepository).saveAndFlush(any(GroupEventParticipant.class));
    }

    @Test
    void joiningTwiceReturnsExistingParticipationWithoutCountingAgain() {
        authorized(GroupRole.MEMBER);
        GroupEventParticipant existing = CalendarTestData.participant(session, user);
        when(participantRepository.findByEvent_IdAndUser_Id(EVENT_ID, CREATOR_ID))
                .thenReturn(Optional.of(existing));
        assertEquals(existing.getJoinedAt(), service.join(GROUP_ID, EVENT_ID).joinedAt());
        verify(participantRepository, never()).countByEvent_IdAndStatus(anyLong(), any());
        verify(participantRepository, never()).saveAndFlush(any());
    }

    @Test
    void removedUserCannotRejoin() {
        authorized(GroupRole.MEMBER);
        GroupEventParticipant removed = CalendarTestData.participant(session, user);
        removed.remove(Instant.now());
        when(participantRepository.findByEvent_IdAndUser_Id(EVENT_ID, CREATOR_ID))
                .thenReturn(Optional.of(removed));
        assertHttp(409, () -> service.join(GROUP_ID, EVENT_ID));
        verify(participantRepository, never()).saveAndFlush(any());
    }

    @Test
    void voluntarilyLeftMemberCanRejoinIfPlacesRemain() {
        authorized(GroupRole.MEMBER);
        GroupEventParticipant left = CalendarTestData.participant(session, user);
        left.leave(Instant.now());
        when(participantRepository.findByEvent_IdAndUser_Id(EVENT_ID, CREATOR_ID))
                .thenReturn(Optional.of(left));
        when(participantRepository.countByEvent_IdAndStatus(EVENT_ID, ParticipantStatus.JOINED))
                .thenReturn(2L);
        when(participantRepository.saveAndFlush(left)).thenReturn(left);
        assertEquals(ParticipantStatus.LEFT, left.getStatus());

        service.join(GROUP_ID, EVENT_ID);
        assertEquals(ParticipantStatus.JOINED, left.getStatus());
        assertNull(left.getLeftAt());
    }

    @Test
    void rejectsWhenSessionIsFull() {
        authorized(GroupRole.MEMBER);
        when(participantRepository.findByEvent_IdAndUser_Id(EVENT_ID, CREATOR_ID))
                .thenReturn(Optional.empty());
        when(participantRepository.countByEvent_IdAndStatus(EVENT_ID, ParticipantStatus.JOINED))
                .thenReturn(3L);
        assertHttp(409, () -> service.join(GROUP_ID, EVENT_ID));
        verify(participantRepository, never()).saveAndFlush(any());
    }

    @Test
    void cannotJoinAlreadyFinishedSession() {
        session = CalendarTestData.event(EventType.IN_PRESENCE_SESSION, user,
                Instant.now().minusSeconds(7200), Instant.now().minusSeconds(3600));
        authorized(GroupRole.MEMBER);
        when(participantRepository.findByEvent_IdAndUser_Id(EVENT_ID, CREATOR_ID))
                .thenReturn(Optional.empty());
        assertHttp(409, () -> service.join(GROUP_ID, EVENT_ID));
        verify(participantRepository, never()).countByEvent_IdAndStatus(anyLong(), any());
    }

    @Test
    void canJoinAlreadyStartedSessionBeforeItsEnd() {
        session = CalendarTestData.event(EventType.IN_PRESENCE_SESSION, user,
                Instant.now().minusSeconds(600), Instant.now().plusSeconds(3600));
        authorized(GroupRole.MEMBER);
        when(participantRepository.findByEvent_IdAndUser_Id(EVENT_ID, CREATOR_ID))
                .thenReturn(Optional.empty());
        when(participantRepository.saveAndFlush(any(GroupEventParticipant.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        assertNotNull(service.join(GROUP_ID, EVENT_ID));
    }

    @Test
    void joiningInformationalEventIsRejected() {
        session = CalendarTestData.event(EventType.EVENT, user);
        authorized(GroupRole.MEMBER);
        assertHttp(400, () -> service.join(GROUP_ID, EVENT_ID));
        verify(participantRepository, never()).saveAndFlush(any());
    }

    @Test
    void cannotJoinOutsideGroup() {
        when(currentUserIdProvider.getCurrentUserId()).thenReturn(CREATOR_ID);
        when(groupRepository.findByIdForUpdate(GROUP_ID)).thenReturn(Optional.of(group));
        when(membershipRepository.findByGroup_IdAndUser_Id(GROUP_ID, CREATOR_ID))
                .thenReturn(Optional.empty());
        assertThrows(GroupNotFoundException.class, () -> service.join(GROUP_ID, EVENT_ID));
        verifyNoInteractions(participantRepository);
    }

    @Test
    void cannotJoinMissingGroup() {
        when(currentUserIdProvider.getCurrentUserId()).thenReturn(CREATOR_ID);
        when(groupRepository.findByIdForUpdate(GROUP_ID)).thenReturn(Optional.empty());
        assertThrows(GroupNotFoundException.class, () -> service.join(GROUP_ID, EVENT_ID));
    }

    @Test
    void cannotJoinMissingEvent() {
        when(currentUserIdProvider.getCurrentUserId()).thenReturn(CREATOR_ID);
        when(groupRepository.findByIdForUpdate(GROUP_ID)).thenReturn(Optional.of(group));
        when(membershipRepository.findByGroup_IdAndUser_Id(GROUP_ID, CREATOR_ID))
                .thenReturn(Optional.of(CalendarTestData.membership(group, user, GroupRole.MEMBER)));
        when(eventRepository.findByIdForUpdate(GROUP_ID, EVENT_ID)).thenReturn(Optional.empty());
        assertThrows(EventNotFoundException.class, () -> service.join(GROUP_ID, EVENT_ID));
    }

    @Test
    void leavingActiveParticipationMarksItLeft() {
        authorized(GroupRole.MEMBER);
        GroupEventParticipant participation = CalendarTestData.participant(session, user);
        when(participantRepository.findByEvent_IdAndUser_Id(EVENT_ID, CREATOR_ID))
                .thenReturn(Optional.of(participation));
        service.leave(GROUP_ID, EVENT_ID);
        assertEquals(ParticipantStatus.LEFT, participation.getStatus());
        assertNotNull(participation.getLeftAt());
    }

    @Test
    void leavingTwiceOrWithoutParticipationIsIdempotent() {
        authorized(GroupRole.MEMBER);
        when(participantRepository.findByEvent_IdAndUser_Id(EVENT_ID, CREATOR_ID))
                .thenReturn(Optional.empty());
        assertDoesNotThrow(() -> service.leave(GROUP_ID, EVENT_ID));
    }

    @Test
    void leavingAlreadyLeftIsIdempotent() {
        authorized(GroupRole.MEMBER);
        GroupEventParticipant participation = CalendarTestData.participant(session, user);
        participation.leave(Instant.now());
        Instant initialExit = participation.getLeftAt();
        when(participantRepository.findByEvent_IdAndUser_Id(EVENT_ID, CREATOR_ID))
                .thenReturn(Optional.of(participation));
        service.leave(GROUP_ID, EVENT_ID);
        assertEquals(initialExit, participation.getLeftAt());
    }

    @Test
    void listsOnlyJoinedParticipants() {
        readonlyAccess();
        GroupEventParticipant participant = CalendarTestData.participant(session, user);
        when(eventRepository.findByIdAndGroup_IdAndDeletedAtIsNull(EVENT_ID, GROUP_ID))
                .thenReturn(Optional.of(session));
        when(participantRepository.findAllByEvent_IdAndStatusOrderByJoinedAtAsc(EVENT_ID, ParticipantStatus.JOINED))
                .thenReturn(List.of(participant));
        List<ParticipantResponse> response = service.getParticipants(GROUP_ID, EVENT_ID);
        assertEquals(1, response.size());
        assertEquals(Long.valueOf(CREATOR_ID), response.get(0).userId());
    }

    @Test
    void cannotListParticipantsForMissingOrWrongTypeEvent() {
        readonlyAccess();
        when(eventRepository.findByIdAndGroup_IdAndDeletedAtIsNull(EVENT_ID, GROUP_ID))
                .thenReturn(Optional.empty());
        assertThrows(EventNotFoundException.class,
                () -> service.getParticipants(GROUP_ID, EVENT_ID));
    }

    @Test
    void cannotListParticipantsForInformationalEvent() {
        readonlyAccess();
        when(eventRepository.findByIdAndGroup_IdAndDeletedAtIsNull(EVENT_ID, GROUP_ID))
                .thenReturn(Optional.of(CalendarTestData.event(EventType.EVENT, user)));
        assertHttp(400, () -> service.getParticipants(GROUP_ID, EVENT_ID));
    }

    @Test
    void outsiderCannotViewParticipants() {
        when(currentUserIdProvider.getCurrentUserId()).thenReturn(CREATOR_ID);
        when(membershipRepository.findByGroup_IdAndUser_Id(GROUP_ID, CREATOR_ID))
                .thenReturn(Optional.empty());
        assertThrows(GroupNotFoundException.class,
                () -> service.getParticipants(GROUP_ID, EVENT_ID));
        verifyNoInteractions(eventRepository);
    }

    @Test
    void creatorCanRemoveAnotherParticipant() {
        authorized(GroupRole.MEMBER);
        GroupEventParticipant participant = CalendarTestData.participant(session, CalendarTestData.user(MEMBER_ID));
        when(participantRepository.findByEvent_IdAndUser_Id(EVENT_ID, MEMBER_ID))
                .thenReturn(Optional.of(participant));

        service.remove(GROUP_ID, EVENT_ID, MEMBER_ID);
        assertEquals(ParticipantStatus.REMOVED, participant.getStatus());
    }

    @Test
    void moderatorCanRemoveParticipantEvenWhenNotCreator() {
        session = CalendarTestData.event(EventType.IN_PRESENCE_SESSION, CalendarTestData.user(MEMBER_ID));
        authorized(GroupRole.MODERATOR);
        GroupEventParticipant participant = CalendarTestData.participant(session, CalendarTestData.user(3L));
        when(participantRepository.findByEvent_IdAndUser_Id(EVENT_ID, 3L))
                .thenReturn(Optional.of(participant));
        service.remove(GROUP_ID, EVENT_ID, 3L);
        assertEquals(ParticipantStatus.REMOVED, participant.getStatus());
    }

    @Test
    void ownerCanModerateEvenWhenNotCreator() {
        session = CalendarTestData.event(EventType.IN_PRESENCE_SESSION, CalendarTestData.user(MEMBER_ID));
        authorized(GroupRole.OWNER);
        GroupEventParticipant participant = CalendarTestData.participant(session, CalendarTestData.user(3L));
        when(participantRepository.findByEvent_IdAndUser_Id(EVENT_ID, 3L))
                .thenReturn(Optional.of(participant));
        service.remove(GROUP_ID, EVENT_ID, 3L);
        assertFalse(participant.isJoined());
    }

    @Test
    void ordinaryMemberCannotRemoveAnotherCreatorsParticipant() {
        session = CalendarTestData.event(EventType.IN_PRESENCE_SESSION, CalendarTestData.user(MEMBER_ID));
        authorized(GroupRole.MEMBER);
        assertThrows(GroupAccessDeniedException.class,
                () -> service.remove(GROUP_ID, EVENT_ID, 3L));
        verifyNoInteractions(participantRepository);
    }

    @Test
    void cannotRemoveSelfWithModerationEndpoint() {
        authorized(GroupRole.MEMBER);
        assertHttp(400, () -> service.remove(GROUP_ID, EVENT_ID, CREATOR_ID));
    }

    @Test
    void removingUnknownParticipantReturnsNotFound() {
        authorized(GroupRole.MEMBER);
        when(participantRepository.findByEvent_IdAndUser_Id(EVENT_ID, MEMBER_ID))
                .thenReturn(Optional.empty());
        assertHttp(404, () -> service.remove(GROUP_ID, EVENT_ID, MEMBER_ID));
    }

    @Test
    void removingAlreadyLeftParticipantDoesNotChangeStatus() {
        authorized(GroupRole.MEMBER);
        GroupEventParticipant participant = CalendarTestData.participant(session, CalendarTestData.user(MEMBER_ID));
        participant.leave(Instant.now());
        when(participantRepository.findByEvent_IdAndUser_Id(EVENT_ID, MEMBER_ID))
                .thenReturn(Optional.of(participant));
        service.remove(GROUP_ID, EVENT_ID, MEMBER_ID);
        assertEquals(ParticipantStatus.LEFT, participant.getStatus());
    }

    @Test
    void groupExitReleasesAllJoinedSessions() {
        GroupEventParticipant first = CalendarTestData.participant(session, user);
        GroupCalendarEvent secondEvent = CalendarTestData.event(EventType.IN_PRESENCE_SESSION, user);
        ReflectionTestUtils.setField(secondEvent, "id", EVENT_ID + 1);
        GroupEventParticipant second = CalendarTestData.participant(secondEvent, user);
        when(participantRepository.findByGroupAndUserAndStatus(GROUP_ID, CREATOR_ID, ParticipantStatus.JOINED))
                .thenReturn(List.of(first, second));

        service.leaveGroupSessions(GROUP_ID, CREATOR_ID);
        assertEquals(ParticipantStatus.LEFT, first.getStatus());
        assertEquals(ParticipantStatus.LEFT, second.getStatus());
        verify(participantRepository).findByGroupAndUserAndStatus(GROUP_ID, CREATOR_ID, ParticipantStatus.JOINED);
    }

    @Test
    void groupExpulsionRemovesAllActiveSessions() {
        GroupEventParticipant participant = CalendarTestData.participant(session, user);
        when(participantRepository.findByGroupAndUserAndStatus(GROUP_ID, CREATOR_ID, ParticipantStatus.JOINED))
                .thenReturn(List.of(participant));

        service.removeGroupSessions(GROUP_ID, CREATOR_ID);
        assertEquals(ParticipantStatus.REMOVED, participant.getStatus());
        assertThrows(IllegalStateException.class, () -> participant.rejoin(Instant.now()));
    }

    @Test
    void cleanupWithNoParticipationsDoesNothing() {
        when(participantRepository.findByGroupAndUserAndStatus(GROUP_ID, CREATOR_ID, ParticipantStatus.JOINED))
                .thenReturn(List.of());
        assertDoesNotThrow(() -> service.leaveGroupSessions(GROUP_ID, CREATOR_ID));
    }
}
