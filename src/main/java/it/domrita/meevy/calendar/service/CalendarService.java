
package it.domrita.meevy.calendar.service;
import it.domrita.meevy.pomodoro.group.model.GroupPomodoro;
import it.domrita.meevy.pomodoro.group.repository.PomodoroRepository;
import it.domrita.meevy.pomodoro.group.service.GroupPomodoroService.StateChanged;

import org.springframework.context.ApplicationEventPublisher;
import it.domrita.meevy.auth.repository.CurrentUserIdProvider;

import it.domrita.meevy.calendar.dto.EventResponse;
import it.domrita.meevy.calendar.exception.EventNotFoundException;
import it.domrita.meevy.calendar.repository.EventRepository;

import java.time.Instant;

import it.domrita.meevy.calendar.dto.EventRequest;
import it.domrita.meevy.calendar.model.GroupCalendarEvent;
import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.calendar.strategy.CreationStrategy;

import it.domrita.meevy.group.exception.GroupNotFoundException;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.group.repository.GroupMembershipRepository;
import it.domrita.meevy.group.repository.StudyGroupRepository;

import it.domrita.meevy.user.model.User;
import it.domrita.meevy.user.repository.UserRepository;

import it.domrita.meevy.calendar.dto.EventUpdateRequest;
import it.domrita.meevy.calendar.repository.ParticipantRepository;
import it.domrita.meevy.calendar.role.ParticipantStatus;

import it.domrita.meevy.group.exception.GroupAccessDeniedException;
import it.domrita.meevy.group.model.GroupMembership;
import it.domrita.meevy.group.role.GroupRole;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
public class CalendarService {

    private final Map<EventType, CreationStrategy> strategies;

    private final StudyGroupRepository groupRepository;
    private final GroupMembershipRepository membershipRepository;
    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final ParticipantRepository participantRepository;
    private final CurrentUserIdProvider currentUserIdProvider;
    private final PomodoroRepository pomodoroRepository;
    private final ApplicationEventPublisher eventPublisher;

    //Spring fornisce tutte le implementazioni dell'interfaccia CreationStrategy.

    public CalendarService(
            List<CreationStrategy> implementations,
            StudyGroupRepository groupRepository,
            GroupMembershipRepository membershipRepository,
            UserRepository userRepository,
            CurrentUserIdProvider currentUserIdProvider,
            ParticipantRepository participantRepository,
            EventRepository eventRepository,
            PomodoroRepository pomodoroRepository,
            ApplicationEventPublisher eventPublisher
    ) {
        this.groupRepository = groupRepository;
        this.membershipRepository = membershipRepository;
        this.userRepository = userRepository;
        this.currentUserIdProvider = currentUserIdProvider;
        this.eventRepository = eventRepository;
        this.participantRepository = participantRepository;
        this.pomodoroRepository = pomodoroRepository;
        this.eventPublisher = eventPublisher;

        this.strategies = new EnumMap<>(EventType.class);

        for (CreationStrategy strategy : implementations) {
            if (strategies.putIfAbsent(strategy.type(), strategy) != null) {
                throw new IllegalStateException(
                        "Strategia duplicata per " + strategy.type()
                );
            }
        }
    }

    // Crea una sessione utilizzando la Strategy associata al tipo richiesto.
    // La transazione comprende anche l'eventuale iscrizione automatica del creatore.
    @Transactional
    public GroupCalendarEvent create(
            Long groupId,
            EventRequest request
    ) {
        if (request == null || request.type() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Tipo di evento obbligatorio."
            );
        }

        Long userId = currentUserIdProvider.getCurrentUserId();

        // Lock coerente con le operazioni sui membri del gruppo.
        StudyGroup group = groupRepository.findByIdForUpdate(groupId)
                .orElseThrow(() -> new GroupNotFoundException(groupId));

        requireMembership(groupId, userId);

        User creator = userRepository.findById(userId)
                .orElseThrow(() -> new BadCredentialsException(
                        "Utente autenticato non presente nel database."
                ));

        CreationStrategy strategy = strategies.get(request.type());

        if (strategy == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Questo tipo di sessione non è ancora disponibile."
            );
        }

        try {
            return strategy.create(group, creator, request);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    ex.getMessage(),
                    ex
            );
        }
    }


    @Transactional(readOnly = true)
    public List<EventResponse> getEvents(
            Long groupId,
            Instant start,
            Instant end
    ) {

        // L'intervallo deve avere una durata positiva.
        if (start == null || end == null || !start.isBefore(end)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "L'intervallo di date non è valido."
            );
        }

        Long userId = currentUserIdProvider.getCurrentUserId();

        // Soltanto i membri del gruppo possono consultare il calendario.
        requireMembership(groupId, userId);

        return eventRepository.findInRange(groupId, start, end)
                .stream()
                .map(EventResponse::from)
                .toList();
    }


    @Transactional(readOnly = true)
    public EventResponse getEvent(Long groupId, Long eventId) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        // Verifica che l'utente possa accedere al gruppo.
        requireMembership(groupId, userId);

        GroupCalendarEvent event = eventRepository
                .findByIdAndGroup_IdAndDeletedAtIsNull(eventId, groupId)
                .orElseThrow(() -> new EventNotFoundException(eventId));

        return EventResponse.from(event);
    }


    private GroupMembership requireMembership(Long groupId, Long userId) {

        return membershipRepository
                .findByGroup_IdAndUser_Id(groupId, userId)
                .orElseThrow(() -> new GroupNotFoundException(groupId));
    }

    @Transactional
    public EventResponse updateEvent(
            Long groupId,
            Long eventId,
            EventUpdateRequest request
    ) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        // Manteniamo lo stesso ordine dei lock delle altre operazioni.
        groupRepository.findByIdForUpdate(groupId)
                .orElseThrow(() -> new GroupNotFoundException(groupId));

        requireMembership(groupId, userId);

        // Blocca l'evento durante la modifica.
        GroupCalendarEvent event = lockEvent(groupId, eventId);

        // Soltanto il creatore può modificare i dettagli.
        if (!event.getCreator().getId().equals(userId)) {
            throw new GroupAccessDeniedException(
                    "Solo il creatore può modificare l'evento."
            );
        }

        requireSupportedType(event);

        // Impedisce di impostare una data di fine già trascorsa
        // per le sessioni in presenza.

        if (event.getType() == EventType.IN_PRESENCE_SESSION
                && request.scheduledEndAt() != null
                && !request.scheduledEndAt().isAfter(Instant.now())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "La data di fine della sessione deve essere futura."
            );
        }

        //Per le sessioni in presenza, il nuovo limiti non può essere inferiore agli iscritti attuali.

        if (event.getType() == EventType.IN_PRESENCE_SESSION
                && request.participantLimit() != null
                && request.participantLimit() > 0) {

            long joined = participantRepository.countByEvent_IdAndStatus(
                    eventId,
                    ParticipantStatus.JOINED
            );

            if (request.participantLimit() < joined) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Il limite non può essere inferiore al numero degli iscritti."
                );
            }
        }

        // Riutilizziamo le validazioni già presenti nell'entità.
        try {
            event.updateDetails(
                    request.title(),
                    request.description(),
                    request.location(),
                    request.scheduledStartAt(),
                    request.scheduledEndAt(),
                    request.participantLimit()
            );
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    ex.getMessage(),
                    ex
            );
        }

        // Il flush applica @PreUpdate prima di costruire la risposta, aggiornando anche updatedAt.

        eventRepository.flush();

        return EventResponse.from(event);
    }

    @Transactional
    public void deleteEvent(Long groupId, Long eventId) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        //Sincronizza l'operazione con le modifiche alle membership.
        groupRepository.findByIdForUpdate(groupId)
                .orElseThrow(() -> new GroupNotFoundException(groupId));

        GroupMembership membership = requireMembership(groupId, userId);

        GroupCalendarEvent event = lockEvent(groupId, eventId);

        boolean creator = event.getCreator().getId().equals(userId);

        GroupRole role = membership.getRole();

        boolean moderator = role == GroupRole.OWNER
                || role == GroupRole.MODERATOR;

        //Il creatore può eliminare; OWNER e MODERATOR possono moderare.
        if (!creator && !moderator) {
            throw new GroupAccessDeniedException(
                    "Non hai i permessi per eliminare questo evento."
            );
        }

        Instant now = Instant.now();

        if (event.getType() == EventType.POMODORO_SESSION) {

            //Il gruppo e l'evento sono già bloccati.
            //Acquisiamo ora il lock sulla sessione Pomodoro.
            GroupPomodoro pomodoro = pomodoroRepository
                    .findByIdForUpdate(groupId, eventId)
                    .orElseThrow(() -> new EventNotFoundException(eventId));

            if (pomodoro.isActive()) {

                //Se il timer è già scaduto, lo completiamo.
                //Altrimenti lo annulliamo conservando lo studio svolto.
                if (!pomodoro.checkExpiration(now)) {
                    pomodoro.cancel(now);
                }
            }

            //Rimozione logica dell'evento
            event.delete(now);

            //La notifica sarà inviata soltanto dopo il commit
            eventPublisher.publishEvent(
                    new StateChanged(groupId, eventId)
            );

            return;
        }

        //Le sessioni in presenza mantengono il comportamento precedente
        requireSupportedType(event);
        event.delete(now);
    }

    private GroupCalendarEvent lockEvent(Long groupId, Long eventId) {

        GroupCalendarEvent event = eventRepository
                .findByIdForUpdate(groupId, eventId)
                .orElseThrow(() -> new EventNotFoundException(eventId));

        if (event.isDeleted()) {
            throw new EventNotFoundException(eventId);
        }

        return event;
    }

    private void requireSupportedType(GroupCalendarEvent event) {

        /*
         * La modifica e l'eliminazione gestite da questo Service
         * riguardano le sessioni in presenza.
         *
         * Il Pomodoro possiede una propria gestione
         * e sarà integrato nel modulo dedicato.
         */
        if (event.getType() != EventType.IN_PRESENCE_SESSION) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Questo tipo di sessione non è gestibile da questo modulo."
            );
        }
    }
}
