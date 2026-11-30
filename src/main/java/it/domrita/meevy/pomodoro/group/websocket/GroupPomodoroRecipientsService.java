package it.domrita.meevy.pomodoro.group.websocket;
import it.domrita.meevy.calendar.repository.ParticipantRepository;
import it.domrita.meevy.calendar.role.ParticipantStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@RequiredArgsConstructor
public class GroupPomodoroRecipientsService {

    private final ParticipantRepository participantRepository;

    //Recupera gli utenti attualmente iscritti al Pomodoro
    @Transactional(
            readOnly = true,
            propagation = Propagation.REQUIRES_NEW
    )
    public List<Long> currentParticipantIds(Long eventId) {

        return participantRepository
                .findAllByEvent_IdAndStatusOrderByJoinedAtAsc(
                        eventId,
                        ParticipantStatus.JOINED
                )
                .stream()
                .map(participant -> participant.getUser().getId())
                .toList();
    }
}