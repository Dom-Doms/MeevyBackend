package it.domrita.meevy.pomodoro.group.websocket;
import it.domrita.meevy.pomodoro.group.service.GroupPomodoroService.StateChanged;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@Profile("!dev")
@RequiredArgsConstructor
public class PomodoroNotifier {

    private static final Logger log = LoggerFactory.getLogger(PomodoroNotifier.class);
    private static final String DESTINATION = "/queue/group-pomodoro-notifications";
    private final GroupPomodoroRecipientsService recipientsService;
    private final SimpMessagingTemplate messagingTemplate;

    //Notifica i partecipanti dopo il commit.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onStateChanged(StateChanged event) {

        try {
            for (Long userId :
                    recipientsService.currentParticipantIds(event.eventId())) {

                try {
                    messagingTemplate.convertAndSendToUser(
                            userId.toString(),
                            DESTINATION,
                            event
                    );

                } catch (RuntimeException ex) {
                    log.warn(
                            "Notifica Pomodoro non inviata all'utente {}",
                            userId, ex
                    );
                }
            }

        } catch (RuntimeException ex) {
            log.warn(
                    "Errore nelle notifiche del Pomodoro {}",
                    event.eventId(), ex
            );
        }
    }

}