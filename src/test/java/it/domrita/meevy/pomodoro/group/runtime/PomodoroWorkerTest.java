
package it.domrita.meevy.pomodoro.group.runtime;
import it.domrita.meevy.calendar.role.PomodoroStatus;
import it.domrita.meevy.pomodoro.group.repository.PomodoroRepository;
import it.domrita.meevy.pomodoro.group.service.GroupPomodoroService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PomodoroWorkerTest {

    @Mock
    private PomodoroRepository repository;

    @Mock
    private GroupPomodoroService service;

    private GroupPomodoroTimerWorker worker;

    @BeforeEach
    void setUp() {
        worker = new GroupPomodoroTimerWorker(
                repository,
                service
        );
    }

    @AfterEach
    void tearDown() {
        // Arresta l'executor anche se un test fallisce.
        worker.stop();
    }

    @Test
    void checksRunning() {
        when(repository.findIdsByStatus(
                eq(PomodoroStatus.RUNNING),
                any(Pageable.class)
        )).thenReturn(List.of(10L, 20L));

        when(service.finishIfExpired(10L)).thenReturn(true);

        worker.run();

        verify(service).finishIfExpired(10L);
        verify(service).finishIfExpired(20L);
        verifyNoMoreInteractions(service);
    }

    @Test
    void ignoresEmpty() {
        when(repository.findIdsByStatus(
                eq(PomodoroStatus.RUNNING),
                any(Pageable.class)
        )).thenReturn(List.of());

        worker.run();

        verifyNoInteractions(service);
    }

    @Test
    void continuesOnError() {
        when(repository.findIdsByStatus(
                eq(PomodoroStatus.RUNNING),
                any(Pageable.class)
        )).thenReturn(List.of(10L, 20L));

        // La prima sessione provoca un errore.
        when(service.finishIfExpired(10L))
                .thenThrow(new IllegalStateException("Errore simulato"));

        assertDoesNotThrow(worker::run);

        // Il worker deve controllare anche la seconda sessione.
        verify(service).finishIfExpired(10L);
        verify(service).finishIfExpired(20L);
    }

    @Test
    void handlesRepositoryError() {
        when(repository.findIdsByStatus(
                eq(PomodoroStatus.RUNNING),
                any(Pageable.class)
        )).thenThrow(new IllegalStateException("Database non disponibile"));

        // Un errore del repository non deve propagarsi dal worker.
        assertDoesNotThrow(worker::run);

        verifyNoInteractions(service);
    }

    @Test
    void startsScheduler() {
        when(repository.findIdsByStatus(
                eq(PomodoroStatus.RUNNING),
                any(Pageable.class)
        )).thenReturn(List.of());

        // Avvia il thread periodico reale.
        worker.start();

        // La prima esecuzione è programmata senza ritardo iniziale.
        verify(repository, timeout(2000)).findIdsByStatus(
                eq(PomodoroStatus.RUNNING),
                any(Pageable.class)
        );
    }
}
