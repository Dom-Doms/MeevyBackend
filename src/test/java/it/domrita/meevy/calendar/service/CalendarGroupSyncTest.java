package it.domrita.meevy.calendar.service;

import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.calendar.CalendarTestData;
import it.domrita.meevy.group.exception.GroupAccessDeniedException;
import it.domrita.meevy.group.exception.OwnerCannotLeaveException;
import it.domrita.meevy.group.model.GroupMembership;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.group.repository.GroupMembershipRepository;
import it.domrita.meevy.group.repository.StudyGroupRepository;
import it.domrita.meevy.group.role.GroupRole;
import it.domrita.meevy.group.service.StudyGroupService;
import it.domrita.meevy.user.model.User;
import it.domrita.meevy.flashcard.repository.FlashcardShareRepository;
import it.domrita.meevy.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import it.domrita.meevy.resource.service.ResourceService;

import java.util.Optional;

import static it.domrita.meevy.calendar.CalendarTestData.*;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

// Verifica che l'uscita dal gruppo e la liberazione dei posti siano coordinate.
@ExtendWith(MockitoExtension.class)
class CalendarGroupSyncTest {

    @Mock private StudyGroupRepository groupRepository;
    @Mock private GroupMembershipRepository membershipRepository;
    @Mock private UserRepository userRepository;
    @Mock private CurrentUserIdProvider currentUserIdProvider;
    @Mock private ParticipantService participantService;
    @Mock
    private ResourceService resourceService;
    @Mock
    private FlashcardShareRepository shareRepo;
    private StudyGroupService service;
    private StudyGroup group;
    private User currentUser;

    @BeforeEach
    void setUp() {
        service = new StudyGroupService(
                groupRepository,
                membershipRepository,
                userRepository,
                currentUserIdProvider,
                participantService,
                resourceService,
                shareRepo
        );

        group = CalendarTestData.group();
        currentUser = CalendarTestData.user(CREATOR_ID);
    }
    private void prepareMember(GroupRole role) {
        when(currentUserIdProvider.getCurrentUserId()).thenReturn(CREATOR_ID);
        when(groupRepository.findByIdForUpdate(GROUP_ID)).thenReturn(Optional.of(group));
        when(membershipRepository.findByGroup_IdAndUser_Id(GROUP_ID, CREATOR_ID))
                .thenReturn(Optional.of(CalendarTestData.membership(group, currentUser, role)));
    }

    @Test
    void removingMemberFreesPlacesBeforeDeletingMembership() {
        prepareMember(GroupRole.OWNER);
        GroupMembership target = CalendarTestData.membership(group,
                CalendarTestData.user(MEMBER_ID), GroupRole.MEMBER);
        when(membershipRepository.findByGroup_IdAndUser_Id(GROUP_ID, MEMBER_ID))
                .thenReturn(Optional.of(target));

        service.removeMember(GROUP_ID, MEMBER_ID);

        InOrder order = inOrder(participantService, membershipRepository);
        order.verify(participantService).removeGroupSessions(GROUP_ID, MEMBER_ID);
        order.verify(membershipRepository).delete(target);
    }

    @Test
    void memberLeavingFreesPlacesBeforeDeletion() {
        prepareMember(GroupRole.MEMBER);
        GroupMembership membership = membershipRepository
                .findByGroup_IdAndUser_Id(GROUP_ID, CREATOR_ID).orElseThrow();
        service.leaveGroup(GROUP_ID);

        InOrder order = inOrder(participantService, membershipRepository);
        order.verify(participantService).leaveGroupSessions(GROUP_ID, CREATOR_ID);
        order.verify(membershipRepository).delete(membership);
    }

    @Test
    void ownerCannotLeaveAndDoesNotTouchSessions() {
        prepareMember(GroupRole.OWNER);
        assertThrows(OwnerCannotLeaveException.class, () -> service.leaveGroup(GROUP_ID));
        verifyNoInteractions(participantService);
    }

    @Test
    void ordinaryMemberCannotExpelAndDoesNotTouchSessions() {
        prepareMember(GroupRole.MEMBER);
        assertThrows(GroupAccessDeniedException.class,
                () -> service.removeMember(GROUP_ID, MEMBER_ID));
        verifyNoInteractions(participantService);
    }

    @Test
    void moderatorCannotExpelOtherModeratorAndDoesNotTouchSessions() {
        prepareMember(GroupRole.MODERATOR);
        when(membershipRepository.findByGroup_IdAndUser_Id(GROUP_ID, MEMBER_ID))
                .thenReturn(Optional.of(CalendarTestData.membership(group,
                        CalendarTestData.user(MEMBER_ID), GroupRole.MODERATOR)));
        assertThrows(GroupAccessDeniedException.class,
                () -> service.removeMember(GROUP_ID, MEMBER_ID));
        verifyNoInteractions(participantService);
    }
}
