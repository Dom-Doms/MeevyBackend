package it.domrita.meevy.pomodoro.group.runtime;

import java.util.Objects;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;

public final class GroupPomodoroRuntime {

    private final Long eventId;

    // Un solo thread alla volta può accedere alla sessione.
    private final Semaphore semaphore = new Semaphore(1, true);

    public GroupPomodoroRuntime(Long eventId) {
        this.eventId = Objects.requireNonNull(eventId);
    }

    public Long getEventId() {
        return eventId;
    }

    public <T> T executeExclusive(Supplier<T> operation) {
        Objects.requireNonNull(operation);

        try {
            semaphore.acquire();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(
                    "Operazione Pomodoro interrotta.", ex
            );
        }

        try {
            return operation.get();
        } finally {
            // Rilascia il semaforo anche in caso di errore.
            semaphore.release();
        }
    }
}