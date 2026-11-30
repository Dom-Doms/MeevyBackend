package it.domrita.meevy.pomodoro.group.runtime;

import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Component
public class GroupPomodoroRuntimeRegistry {

    // Associa ogni sessione al proprio Runtime.
    private final ConcurrentMap<Long, GroupPomodoroRuntime> runtimes =
            new ConcurrentHashMap<>();

    public GroupPomodoroRuntime getOrCreate(Long eventId) {
        Objects.requireNonNull(eventId);

        // Crea il Runtime soltanto se non esiste già.
        return runtimes.computeIfAbsent(
                eventId,
                GroupPomodoroRuntime::new
        );
    }
}