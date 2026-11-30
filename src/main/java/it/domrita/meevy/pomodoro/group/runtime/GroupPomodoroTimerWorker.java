package it.domrita.meevy.pomodoro.group.runtime;
import it.domrita.meevy.calendar.role.PomodoroStatus;
import it.domrita.meevy.pomodoro.group.repository.PomodoroRepository;
import it.domrita.meevy.pomodoro.group.service.GroupPomodoroService;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Component
public class GroupPomodoroTimerWorker implements Runnable {

    private static final Logger log =
            LoggerFactory.getLogger(GroupPomodoroTimerWorker.class);

    private final PomodoroRepository pomodoroRepository;
    private final GroupPomodoroService pomodoroService;

    // Executor Java con un thread dedicato al controllo dei timer.
    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor(task -> {
                Thread thread = new Thread(
                        task,
                        "group-pomodoro-timer"
                );

                thread.setDaemon(true);
                return thread;
            });

    public GroupPomodoroTimerWorker(
            PomodoroRepository pomodoroRepository,
            GroupPomodoroService pomodoroService
    ) {
        this.pomodoroRepository = pomodoroRepository;
        this.pomodoroService = pomodoroService;
    }

    //Avvia il controllo periodico quando Spring Boot ha completato l'avvio
    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        scheduler.scheduleWithFixedDelay(
                this,
                0,
                1,
                TimeUnit.SECONDS
        );
    }

    //Il thread cerca le sessioni RUNNING e verifica se devono essere completate
    @Override
    public void run() {
        try {
            List<Long> eventIds = pomodoroRepository.findIdsByStatus(
                    PomodoroStatus.RUNNING,
                    Pageable.unpaged()
            );

            for (Long eventId : eventIds) {

                if (Thread.currentThread().isInterrupted()) {
                    return;
                }

                try {
                    boolean completed =
                            pomodoroService.finishIfExpired(eventId);

                    if (completed) {
                        log.debug(
                                "Pomodoro {} completato automaticamente.",
                                eventId
                        );
                    }

                } catch (RuntimeException ex) {
                    // Un errore su una sessione non blocca le altre.
                    log.error(
                            "Errore nel controllo del Pomodoro {}.",
                            eventId,
                            ex
                    );
                }
            }

        } catch (RuntimeException ex) {
            //Impedisce che un errore interrompa il controllo periodico.
            log.error(
                    "Errore durante la scansione dei Pomodoro attivi.",
                    ex
            );
        }
    }

    //Arresta il thread quando l'applicazione viene chiusa.
    @PreDestroy
    public void stop() {
        scheduler.shutdown();

        try {
            if (!scheduler.awaitTermination(3, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }

        } catch (InterruptedException ex) {
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}