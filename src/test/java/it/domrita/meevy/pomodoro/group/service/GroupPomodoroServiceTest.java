
package it.domrita.meevy.pomodoro.group.service;
import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.calendar.CalendarTestData;
import it.domrita.meevy.calendar.model.GroupCalendarEvent;
import it.domrita.meevy.calendar.repository.EventRepository;
import it.domrita.meevy.calendar.repository.ParticipantRepository;
import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.calendar.role.PomodoroStatus;
import it.domrita.meevy.calendar.role.StartMode;
import it.domrita.meevy.group.exception.GroupAccessDeniedException;
import it.domrita.meevy.group.exception.GroupNotFoundException;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.group.repository.GroupMembershipRepository;
import it.domrita.meevy.group.repository.StudyGroupRepository;
import it.domrita.meevy.pomodoro.group.dto.GroupPomodoroResponse;
import it.domrita.meevy.pomodoro.group.model.GroupPomodoro;
import it.domrita.meevy.pomodoro.group.repository.PomodoroRepository;
import it.domrita.meevy.pomodoro.group.runtime.GroupPomodoroRuntimeRegistry;
import it.domrita.meevy.user.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GroupPomodoroServiceTest {

    private static final Long GROUP_ID = 10L;
    private static final Long EVENT_ID = 20L;
    private static final Long USER_ID = 1L;

    @Mock private PomodoroRepository pomodoroRepository;
    @Mock private StudyGroupRepository groupRepository;
    @Mock private EventRepository eventRepository;
    @Mock private GroupMembershipRepository membershipRepository;
    @Mock private ParticipantRepository participantRepository;
    @Mock private CurrentUserIdProvider currentUserIdProvider;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private PlatformTransactionManager transactionManager;

    private GroupPomodoroService service;
    private StudyGroup group;
    private User user;
    private GroupCalendarEvent event;
    private GroupPomodoro pomodoro;

    @BeforeEach
    void setUp() {
        service = new GroupPomodoroService(
                new GroupPomodoroRuntimeRegistry(),
                pomodoroRepository,
                groupRepository,
                eventRepository,
                membershipRepository,
                participantRepository,
                currentUserIdProvider,
                eventPublisher,
                transactionManager
        );

        group = CalendarTestData.group();
        user = CalendarTestData.user(USER_ID);

        event = CalendarTestData.event(
                EventType.POMODORO_SESSION,
                user,
                Instant.now().minusSeconds(20),
                Instant.now().plusSeconds(140)
        );

        pomodoro = new GroupPomodoro(
                event, 60, 20, 2, StartMode.NOW
        );
    }

    // Simula le transazioni senza avviare un database.
    private void transaction() {
        when(transactionManager.getTransaction(
                any(TransactionDefinition.class)
        )).thenAnswer(invocation -> new SimpleTransactionStatus());
    }

    // Configura un partecipante autorizzato.
    private void allow() {
        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(USER_ID);

        when(groupRepository.findByIdForUpdate(GROUP_ID))
                .thenReturn(Optional.of(group));

        when(membershipRepository.existsByGroup_IdAndUser_Id(
                GROUP_ID, USER_ID
        )).thenReturn(true);

        when(eventRepository.findByIdForUpdate(GROUP_ID, EVENT_ID))
                .thenReturn(Optional.of(event));

        when(participantRepository.findByEvent_IdAndUser_Id(
                EVENT_ID, USER_ID
        )).thenReturn(Optional.of(
                CalendarTestData.participant(event, user)
        ));

        when(pomodoroRepository.findByIdForUpdate(GROUP_ID, EVENT_ID))
                .thenReturn(Optional.of(pomodoro));
    }

    @Test
    void pauses() {
        transaction();
        allow();

        GroupPomodoroResponse response =
                service.pause(GROUP_ID, EVENT_ID);

        assertEquals(PomodoroStatus.PAUSED, response.status());
        assertNotNull(pomodoro.getPausedAt());

        verify(pomodoroRepository).flush();
        verify(eventPublisher).publishEvent(
                any(GroupPomodoroService.StateChanged.class)
        );
    }

    @Test
    void resumes() {
        pomodoro.pause(Instant.now().minusSeconds(5));

        transaction();
        allow();

        GroupPomodoroResponse response =
                service.resume(GROUP_ID, EVENT_ID);

        assertEquals(PomodoroStatus.RUNNING, response.status());
        assertNull(pomodoro.getPausedAt());
        assertTrue(pomodoro.getAccumulatedPauseSeconds() >= 5);
    }

    @Test
    void cancels() {
        transaction();
        allow();

        GroupPomodoroResponse response =
                service.cancel(GROUP_ID, EVENT_ID);

        assertEquals(PomodoroStatus.CANCELLED, response.status());
        assertTrue(response.studiedSeconds() > 0);
        assertNotNull(response.endedAt());
    }

    @Test
    void starts() {
        pomodoro = new GroupPomodoro(
                event, 60, 20, 2, StartMode.SCHEDULED
        );

        transaction();
        allow();

        GroupPomodoroResponse response =
                service.start(GROUP_ID, EVENT_ID);

        assertEquals(PomodoroStatus.RUNNING, response.status());
        assertNotNull(response.startedAt());
    }

    @Test
    void rejectsEarlyStart() {
        event = CalendarTestData.event(
                EventType.POMODORO_SESSION,
                user,
                Instant.now().plusSeconds(3600),
                Instant.now().plusSeconds(3760)
        );

        pomodoro = new GroupPomodoro(
                event, 60, 20, 2, StartMode.SCHEDULED
        );

        transaction();
        allow();

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.start(GROUP_ID, EVENT_ID)
        );

        assertEquals(409, ex.getStatusCode().value());
        assertEquals(PomodoroStatus.READY, pomodoro.getStatus());

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void rejectsInvalidAction() {
        transaction();
        allow();

        // Un Pomodoro RUNNING non può essere ripreso.
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.resume(GROUP_ID, EVENT_ID)
        );

        assertEquals(409, ex.getStatusCode().value());
        assertEquals(PomodoroStatus.RUNNING, pomodoro.getStatus());

        verify(pomodoroRepository, never()).flush();
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void rejectsOutsider() {
        transaction();

        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(USER_ID);

        when(groupRepository.findByIdForUpdate(GROUP_ID))
                .thenReturn(Optional.of(group));

        // L'utente non appartiene al gruppo.
        assertThrows(GroupNotFoundException.class,
                () -> service.pause(GROUP_ID, EVENT_ID));

        verifyNoInteractions(pomodoroRepository);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void rejectsNonParticipant() {
        transaction();

        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(USER_ID);

        when(groupRepository.findByIdForUpdate(GROUP_ID))
                .thenReturn(Optional.of(group));

        when(membershipRepository.existsByGroup_IdAndUser_Id(
                GROUP_ID, USER_ID
        )).thenReturn(true);

        when(eventRepository.findByIdForUpdate(GROUP_ID, EVENT_ID))
                .thenReturn(Optional.of(event));

        // È membro del gruppo, ma non partecipa al Pomodoro.
        assertThrows(GroupAccessDeniedException.class,
                () -> service.pause(GROUP_ID, EVENT_ID));

        verifyNoInteractions(pomodoroRepository);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void readsState() {
        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(USER_ID);

        when(membershipRepository.existsByGroup_IdAndUser_Id(
                GROUP_ID, USER_ID
        )).thenReturn(true);

        when(eventRepository.findByIdAndGroup_IdAndDeletedAtIsNull(
                EVENT_ID, GROUP_ID
        )).thenReturn(Optional.of(event));

        when(pomodoroRepository.findByEvent_IdAndEvent_Group_Id(
                EVENT_ID, GROUP_ID
        )).thenReturn(Optional.of(pomodoro));

        GroupPomodoroResponse response =
                service.getState(GROUP_ID, EVENT_ID);

        assertEquals(PomodoroStatus.RUNNING, response.status());

        // La lettura non deve modificare il timer.
        verify(pomodoroRepository, never()).flush();
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void expires() {
        event = CalendarTestData.event(
                EventType.POMODORO_SESSION,
                user,
                Instant.now().minusSeconds(200),
                Instant.now().minusSeconds(40)
        );

        pomodoro = new GroupPomodoro(
                event, 60, 20, 2, StartMode.NOW
        );

        transaction();

        when(eventRepository.findById(EVENT_ID))
                .thenReturn(Optional.of(event));

        when(groupRepository.findByIdForUpdate(GROUP_ID))
                .thenReturn(Optional.of(group));

        when(eventRepository.findByIdForUpdate(GROUP_ID, EVENT_ID))
                .thenReturn(Optional.of(event));

        when(pomodoroRepository.findByIdForUpdate(GROUP_ID, EVENT_ID))
                .thenReturn(Optional.of(pomodoro));

        boolean completed = service.finishIfExpired(EVENT_ID);

        assertTrue(completed);
        assertEquals(PomodoroStatus.COMPLETED, pomodoro.getStatus());
        assertEquals(120, pomodoro.getActualStudySeconds());

        verify(pomodoroRepository).flush();
        verify(eventPublisher).publishEvent(
                any(GroupPomodoroService.StateChanged.class)
        );
    }
}
