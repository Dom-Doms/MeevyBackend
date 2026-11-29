
package it.domrita.meevy.calendar.service;

import it.domrita.meevy.auth.repository.CurrentUserIdProvider;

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
    private final UserRepository userRepository;
    private final CurrentUserIdProvider currentUserIdProvider;

    //Spring fornisce tutte le implementazioni dell'interfaccia CreationStrategy.

    public CalendarService(
            List<CreationStrategy> implementations,
            StudyGroupRepository groupRepository,
            GroupMembershipRepository membershipRepository,
            UserRepository userRepository,
            CurrentUserIdProvider currentUserIdProvider
    ) {
        this.groupRepository = groupRepository;
        this.membershipRepository = membershipRepository;
        this.userRepository = userRepository;
        this.currentUserIdProvider = currentUserIdProvider;

        this.strategies = new EnumMap<>(EventType.class);

        for (CreationStrategy strategy : implementations) {
            if (strategies.putIfAbsent(strategy.type(), strategy) != null) {
                throw new IllegalStateException(
                        "Strategia duplicata per " + strategy.type()
                );
            }
        }
    }

    // Crea un evento utilizzando la strategia richiesta.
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

        if (!membershipRepository.existsByGroup_IdAndUser_Id(
                groupId,
                userId
        )) {
            throw new GroupNotFoundException(groupId);
        }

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

        return strategy.create(group, creator, request);
    }
}
