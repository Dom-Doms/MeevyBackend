
package it.domrita.meevy.pomodoro.group.websocket;
import it.domrita.meevy.pomodoro.group.service.GroupPomodoroService.StateChanged;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PomodoroNotifierTest {

    @Mock
    private GroupPomodoroRecipientsService recipientsService;

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @InjectMocks
    private PomodoroNotifier notifier;

    private static final String DESTINATION =
            "/queue/group-pomodoro-notifications";

    @Test
    void notifiesParticipants() {
        StateChanged event = new StateChanged(10L, 20L);

        when(recipientsService.currentParticipantIds(20L))
                .thenReturn(List.of(1L, 2L));

        notifier.onStateChanged(event);

        // Ogni partecipante riceve la stessa notifica.
        verify(messagingTemplate).convertAndSendToUser(
                "1", DESTINATION, event
        );

        verify(messagingTemplate).convertAndSendToUser(
                "2", DESTINATION, event
        );

        verifyNoMoreInteractions(messagingTemplate);
    }

    @Test
    void ignoresEmpty() {
        StateChanged event = new StateChanged(10L, 20L);

        when(recipientsService.currentParticipantIds(20L))
                .thenReturn(List.of());

        notifier.onStateChanged(event);

        verifyNoInteractions(messagingTemplate);
    }

    @Test
    void continuesOnError() {
        StateChanged event = new StateChanged(10L, 20L);

        when(recipientsService.currentParticipantIds(20L))
                .thenReturn(List.of(1L, 2L));

        // Un invio fallisce, ma il secondo deve essere eseguito.
        doThrow(new IllegalStateException("Errore simulato"))
                .when(messagingTemplate)
                .convertAndSendToUser("1", DESTINATION, event);

        assertDoesNotThrow(() ->
                notifier.onStateChanged(event)
        );

        verify(messagingTemplate).convertAndSendToUser(
                "2", DESTINATION, event
        );
    }

    @Test
    void handlesLookupError() {
        StateChanged event = new StateChanged(10L, 20L);

        when(recipientsService.currentParticipantIds(20L))
                .thenThrow(new IllegalStateException("Errore database"));

        assertDoesNotThrow(() ->
                notifier.onStateChanged(event)
        );

        verifyNoInteractions(messagingTemplate);
    }
}
