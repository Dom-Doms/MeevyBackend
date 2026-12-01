package it.domrita.meevy.calendar.service;

import it.domrita.meevy.auth.repository.CurrentUserIdProvider;

import it.domrita.meevy.calendar.dto.ParticipantResponse;
import it.domrita.meevy.calendar.exception.EventNotFoundException;
import it.domrita.meevy.calendar.model.GroupCalendarEvent;
import it.domrita.meevy.calendar.model.GroupEventParticipant;
import it.domrita.meevy.calendar.repository.EventRepository;
import it.domrita.meevy.calendar.repository.ParticipantRepository;
import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.calendar.role.ParticipantStatus;

import it.domrita.meevy.group.exception.GroupNotFoundException;
import it.domrita.meevy.group.model.GroupMembership;
import it.domrita.meevy.group.repository.GroupMembershipRepository;
import it.domrita.meevy.group.repository.StudyGroupRepository;

import it.domrita.meevy.group.exception.GroupAccessDeniedException;
import it.domrita.meevy.group.role.GroupRole;


import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Propagation;
import it.domrita.meevy.pomodoro.group.model.GroupPomodoro;
import it.domrita.meevy.pomodoro.group.repository.PomodoroRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ParticipantService {

    private final StudyGroupRepository groupRepository;
    private final GroupMembershipRepository membershipRepository;
    private final EventRepository eventRepository;
    private final ParticipantRepository participantRepository;
    private final CurrentUserIdProvider currentUserIdProvider;
    private final PomodoroRepository pomodoroRepository;

    @Transactional
    public ParticipantResponse join(Long groupId, Long eventId) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        // Il gruppo viene bloccato prima dell'evento.
        lockGroup(groupId);

        GroupMembership membership = requireMembership(groupId, userId);

        GroupCalendarEvent event = lockEvent(groupId, eventId);

        Optional<GroupEventParticipant> existing =
                participantRepository.findByEvent_IdAndUser_Id(
                        eventId,
                        userId
                );

        // Se è già iscritto, non creiamo una seconda partecipazione.
        if (existing.isPresent()) {

            GroupEventParticipant participant = existing.get();

            // Un utente già iscritto non occupa un secondo posto.
            if (participant.isJoined()) {
                return ParticipantResponse.from(participant);
            }

            // Chi è stato rimosso non può reiscriversi autonomamente.
            if (participant.getStatus() == ParticipantStatus.REMOVED) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Sei stato rimosso da questa sessione."
                );
            }
        }

        //Consente l'iscrizione anche a sessione iniziata,ma non dopo il suo orario di fine.

        Instant now = Instant.now();

        if (event.getType() == EventType.IN_PRESENCE_SESSION) {

            //La sessione in presenza termina all'orario previsto.
            if (!now.isBefore(event.getScheduledEndAt())) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "La sessione è già terminata."
                );
            }

        } else if (event.getType() == EventType.POMODORO_SESSION) {

            //Per il Pomodoro conta lo stato effettivo del timer:
            //le pause manuali possono prolungare la sessione.
            GroupPomodoro pomodoro = pomodoroRepository
                    .findByEvent_IdAndEvent_Group_Id(eventId, groupId)
                    .orElseThrow(() -> new EventNotFoundException(eventId));

            if (pomodoro.isFinished()) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Il Pomodoro è già terminato."
                );
            }
        }

        long joined = participantRepository.countByEvent_IdAndStatus(
                eventId,
                ParticipantStatus.JOINED
        );

        if (joined >= event.getParticipantLimit()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "La sessione ha raggiunto il limite di partecipanti."
            );
        }

        GroupEventParticipant participant;

        if (existing.isPresent()) {

            participant = existing.get();

            // Riattiva la partecipazione già presente nel database.
            participant.rejoin(now);

        } else {

            participant = new GroupEventParticipant(
                    event,
                    membership.getUser(),
                    now
            );
        }

        GroupEventParticipant saved =
                participantRepository.saveAndFlush(participant);

        return ParticipantResponse.from(saved);
    }

    @Transactional
    public void leave(Long groupId, Long eventId) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        lockGroup(groupId);

        requireMembership(groupId, userId);

        lockEvent(groupId, eventId);

        Optional<GroupEventParticipant> participant =
                participantRepository.findByEvent_IdAndUser_Id(
                        eventId,
                        userId
                );

        // La richiesta è idempotente: uscire due volte non provoca errori.
        if (participant.isEmpty() || !participant.get().isJoined()) {
            return;
        }

        participant.get().leave(Instant.now());
    }

    // Rimuove un partecipante da una sessione in presenza.
// Possono farlo il creatore della sessione, l'OWNER e i MODERATOR.

    @Transactional
    public void remove(
            Long groupId,
            Long eventId,
            Long targetUserId
    ) {
        Long userId = currentUserIdProvider.getCurrentUserId();

        lockGroup(groupId);

        GroupMembership membership = requireMembership(groupId, userId);

        GroupCalendarEvent event = lockEvent(groupId, eventId);

        requirePresence(event);

        boolean creator = event.getCreator().getId().equals(userId);

        GroupRole role = membership.getRole();

        boolean moderator = role == GroupRole.OWNER
                || role == GroupRole.MODERATOR;

        if (!creator && !moderator) {
            throw new GroupAccessDeniedException(
                    "Non hai i permessi per rimuovere partecipanti."
            );
        }

        // Per uscire personalmente si usa l'endpoint dedicato.
        if (userId.equals(targetUserId)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Per abbandonare la sessione utilizza l'apposita funzionalità."
            );
        }

        GroupEventParticipant participant = participantRepository
                .findByEvent_IdAndUser_Id(eventId, targetUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Partecipante non trovato."
                ));

        // Se è già uscito o è stato rimosso, non facciamo nulla.
        if (participant.isJoined()) {
            participant.remove(Instant.now());
        }
    }

    @Transactional(readOnly = true)
    public List<ParticipantResponse> getParticipants(
            Long groupId,
            Long eventId
    ) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        requireMembership(groupId, userId);

        GroupCalendarEvent event = eventRepository
                .findByIdAndGroup_IdAndDeletedAtIsNull(eventId, groupId)
                .orElseThrow(() -> new EventNotFoundException(eventId));

        //Entrambi gli eventi(sessione e pomodoro) permettono di consultare gli iscritti.
        requireSession(event);

        // Mostriamo soltanto gli utenti attualmente iscritti.
        return participantRepository
                .findAllByEvent_IdAndStatusOrderByJoinedAtAsc(
                        eventId,
                        ParticipantStatus.JOINED
                )
                .stream()
                .map(ParticipantResponse::from)
                .toList();
    }

    private void updateGroupSessions(
            Long groupId,
            Long userId,
            boolean removed
    ) {

        // Recupera soltanto le partecipazioni ancora attive.
        List<GroupEventParticipant> participants =
                participantRepository.findByGroupAndUserAndStatus(groupId, userId, ParticipantStatus.JOINED);

        Instant now = Instant.now();

        for (GroupEventParticipant participant : participants) {
            if (removed) {participant.remove(now);
            } else {participant.leave(now);}
        }
    }

    // Libera i posti quando un utente abbandona il gruppo.
    @Transactional(propagation = Propagation.MANDATORY)
    public void leaveGroupSessions(Long groupId, Long userId) {

        updateGroupSessions(groupId, userId, false);
    }

    // Libera i posti quando un utente viene espulso dal gruppo.
    @Transactional(propagation = Propagation.MANDATORY)
    public void removeGroupSessions(Long groupId, Long userId) {

        updateGroupSessions(groupId, userId, true);
    }
    private void lockGroup(Long groupId) {

        groupRepository.findByIdForUpdate(groupId)
                .orElseThrow(() -> new GroupNotFoundException(groupId));
    }

    private GroupMembership requireMembership(Long groupId, Long userId) {

        return membershipRepository
                .findByGroup_IdAndUser_Id(groupId, userId)
                .orElseThrow(() -> new GroupNotFoundException(groupId));
    }


    private GroupCalendarEvent lockEvent(Long groupId, Long eventId) {

        GroupCalendarEvent event = eventRepository
                .findByIdForUpdate(groupId, eventId)
                .orElseThrow(() -> new EventNotFoundException(eventId));

        requireSession(event);

        return event;
    }

    private void requireSession(GroupCalendarEvent event) {

        if (event.getType() != EventType.IN_PRESENCE_SESSION
                && event.getType() != EventType.POMODORO_SESSION) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Questo evento non supporta le iscrizioni."
            );
        }
    }
    private void requirePresence(GroupCalendarEvent event) {

        if (event.getType() != EventType.IN_PRESENCE_SESSION) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Le iscrizioni sono disponibili solo per le sessioni in presenza."
            );
        }
    }
}