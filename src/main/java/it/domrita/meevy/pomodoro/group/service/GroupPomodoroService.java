package it.domrita.meevy.pomodoro.group.service;
import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.calendar.exception.EventNotFoundException;
import it.domrita.meevy.calendar.model.GroupCalendarEvent;
import it.domrita.meevy.calendar.repository.EventRepository;
import it.domrita.meevy.calendar.repository.ParticipantRepository;
import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.calendar.role.StartMode;
import it.domrita.meevy.group.exception.GroupAccessDeniedException;
import it.domrita.meevy.group.exception.GroupNotFoundException;
import it.domrita.meevy.group.repository.GroupMembershipRepository;
import it.domrita.meevy.group.repository.StudyGroupRepository;
import it.domrita.meevy.pomodoro.group.dto.GroupPomodoroResponse;
import it.domrita.meevy.pomodoro.group.model.GroupPomodoro;
import it.domrita.meevy.pomodoro.group.repository.PomodoroRepository;
import it.domrita.meevy.pomodoro.group.runtime.GroupPomodoroRuntimeRegistry;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.Objects;
import java.util.function.BiConsumer;

@Service
public class GroupPomodoroService {

    private final GroupPomodoroRuntimeRegistry runtimeRegistry;
    private final PomodoroRepository pomodoroRepository;
    private final StudyGroupRepository groupRepository;
    private final EventRepository eventRepository;
    private final GroupMembershipRepository membershipRepository;
    private final ParticipantRepository participantRepository;
    private final CurrentUserIdProvider currentUserIdProvider;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate transactions;

    //segnala una modifica confermata.
    public record StateChanged(Long groupId, Long eventId) {
    }

    public GroupPomodoroService(
            GroupPomodoroRuntimeRegistry runtimeRegistry,
            PomodoroRepository pomodoroRepository,
            StudyGroupRepository groupRepository,
            EventRepository eventRepository,
            GroupMembershipRepository membershipRepository,
            ParticipantRepository participantRepository,
            CurrentUserIdProvider currentUserIdProvider,
            ApplicationEventPublisher eventPublisher,
            PlatformTransactionManager transactionManager
    ) {
        this.runtimeRegistry = runtimeRegistry;
        this.pomodoroRepository = pomodoroRepository;
        this.groupRepository = groupRepository;
        this.eventRepository = eventRepository;
        this.membershipRepository = membershipRepository;
        this.participantRepository = participantRepository;
        this.currentUserIdProvider = currentUserIdProvider;
        this.eventPublisher = eventPublisher;

        this.transactions = new TransactionTemplate(transactionManager);

        //Garantisce il commit prima del rilascio del semaforo
        this.transactions.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW
        );
    }

    public GroupPomodoroResponse start(Long groupId, Long eventId) {
        return mutate(groupId, eventId, (pomodoro, now) -> {

            //Una sessione programmata non parte prima dell'orario previsto
            if (pomodoro.getStartMode() == StartMode.SCHEDULED
                    && now.isBefore(pomodoro.getEvent().getScheduledStartAt())) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "La sessione non può iniziare prima dell'orario previsto."
                );
            }

            pomodoro.start(now);
        });
    }

    public GroupPomodoroResponse pause(Long groupId, Long eventId) {
        return mutate(
                groupId, eventId,
                (pomodoro, now) -> pomodoro.pause(now)
        );
    }

    public GroupPomodoroResponse resume(Long groupId, Long eventId) {
        return mutate(
                groupId, eventId,
                (pomodoro, now) -> pomodoro.resume(now)
        );
    }

    public GroupPomodoroResponse cancel(Long groupId, Long eventId) {
        return mutate(
                groupId, eventId,
                (pomodoro, now) -> pomodoro.cancel(now)
        );
    }

    //Legge lo stato senza modificarlo
    @Transactional(readOnly = true)
    public GroupPomodoroResponse getState(Long groupId, Long eventId) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        requireMembership(groupId, userId);

        eventRepository.findByIdAndGroup_IdAndDeletedAtIsNull(
                eventId, groupId
        ).orElseThrow(() -> new EventNotFoundException(eventId));

        GroupPomodoro pomodoro = pomodoroRepository
                .findByEvent_IdAndEvent_Group_Id(eventId, groupId)
                .orElseThrow(() -> new EventNotFoundException(eventId));

        return GroupPomodoroResponse.from(pomodoro, Instant.now());
    }

    //Esegue una modifica richiesta da un partecipante
    private GroupPomodoroResponse mutate(
            Long groupId,
            Long eventId,
            BiConsumer<GroupPomodoro, Instant> operation
    ) {
        Objects.requireNonNull(operation);

        Long userId = currentUserIdProvider.getCurrentUserId();

        return runtimeRegistry.getOrCreate(eventId).executeExclusive(
                () -> transactions.execute(transaction -> {

                    lockGroup(groupId);

                    requireMembership(groupId, userId);
                    GroupCalendarEvent event = lockEvent(groupId, eventId);
                    requirePomodoro(event);
                    requireParticipant(eventId, userId);
                    GroupPomodoro pomodoro = lockPomodoro(groupId, eventId);
                    Instant now = Instant.now();

                    //Se il tempo è già scaduto, completa la sessione
                    boolean expired = pomodoro.checkExpiration(now);

                    if (!expired) {
                        try {
                            operation.accept(pomodoro, now);
                        } catch (IllegalStateException ex) {
                            throw new ResponseStatusException(
                                    HttpStatus.CONFLICT,
                                    ex.getMessage(),
                                    ex
                            );
                        }
                    }

                    pomodoroRepository.flush();
                    eventPublisher.publishEvent(
                            new StateChanged(groupId, eventId)
                    );

                    return GroupPomodoroResponse.from(pomodoro, now);
                })
        );
    }

    //Chiamato dal thread per terminare una sessione scaduta
    public boolean finishIfExpired(Long eventId) {

        return runtimeRegistry.getOrCreate(eventId).executeExclusive(
                () -> transactions.execute(transaction -> {

                    // Individua il gruppo prima di acquisire i lock.
                    GroupCalendarEvent reference =
                            eventRepository.findById(eventId).orElse(null);

                    if (reference == null || reference.isDeleted()) {
                        return false;
                    }

                    Long groupId = reference.getGroup().getId();

                    if (groupRepository.findByIdForUpdate(groupId).isEmpty()) {
                        return false;
                    }

                    GroupCalendarEvent event = eventRepository
                            .findByIdForUpdate(groupId, eventId)
                            .orElse(null);

                    if (event == null || event.getType() != EventType.POMODORO_SESSION) {
                        return false;
                    }

                    GroupPomodoro pomodoro = pomodoroRepository
                            .findByIdForUpdate(groupId, eventId)
                            .orElse(null);

                    if (pomodoro == null) {
                        return false;
                    }

                    boolean completed = pomodoro.checkExpiration(Instant.now());

                    if (completed) {
                        pomodoroRepository.flush();

                        eventPublisher.publishEvent(
                                new StateChanged(groupId, eventId)
                        );
                    }

                    return completed;
                })
        );
    }

    private void lockGroup(Long groupId) {
        groupRepository.findByIdForUpdate(groupId)
                .orElseThrow(() -> new GroupNotFoundException(groupId));
    }

    private GroupCalendarEvent lockEvent(Long groupId, Long eventId) {
        return eventRepository.findByIdForUpdate(groupId, eventId)
                .orElseThrow(() -> new EventNotFoundException(eventId));
    }

    private GroupPomodoro lockPomodoro(Long groupId, Long eventId) {
        return pomodoroRepository.findByIdForUpdate(groupId, eventId)
                .orElseThrow(() -> new EventNotFoundException(eventId));
    }

    private void requireMembership(Long groupId, Long userId) {
        if (!membershipRepository.existsByGroup_IdAndUser_Id(groupId, userId)) {
            throw new GroupNotFoundException(groupId);
        }
    }

    private void requireParticipant(Long eventId, Long userId) {
        boolean joined = participantRepository
                .findByEvent_IdAndUser_Id(eventId, userId)
                .map(participant -> participant.isJoined())
                .orElse(false);

        if (!joined) {
            throw new GroupAccessDeniedException(
                    "Solo i partecipanti iscritti possono controllare il Pomodoro."
            );
        }
    }

    private void requirePomodoro(GroupCalendarEvent event) {
        if (event.getType() != EventType.POMODORO_SESSION) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "L'evento non è una sessione Pomodoro."
            );
        }
    }
}