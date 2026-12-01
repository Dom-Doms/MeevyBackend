
package it.domrita.meevy.pomodoro.group.runtime;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.jupiter.api.Assertions.*;

class PomodoroRuntimeTest {

    //Attende un segnale senza rischiare di bloccare il test per sempre.
    private void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("Timeout del test concorrente.");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AssertionError(ex);
        }
    }

    @Test
    void sharesRuntime() {
        GroupPomodoroRuntimeRegistry registry =
                new GroupPomodoroRuntimeRegistry();

        GroupPomodoroRuntime first = registry.getOrCreate(10L);
        GroupPomodoroRuntime second = registry.getOrCreate(10L);
        GroupPomodoroRuntime other = registry.getOrCreate(20L);

        // Stesso Pomodoro: stesso semaforo.
        assertSame(first, second);

        // Pomodoro diverso: semaforo indipendente.
        assertNotSame(first, other);
    }

    @Test
    void serializesCalls() throws Exception {
        GroupPomodoroRuntime runtime =
                new GroupPomodoroRuntime(10L);

        ExecutorService pool = Executors.newFixedThreadPool(2);

        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch secondStarted = new CountDownLatch(1);

        AtomicBoolean secondEntered = new AtomicBoolean(false);

        try {
            // Il primo thread acquisisce il semaforo e lo mantiene.
            Future<Integer> first = pool.submit(() ->
                    runtime.executeExclusive(() -> {
                        entered.countDown();
                        await(release);
                        return 1;
                    })
            );

            await(entered);

            // Il secondo thread tenta di entrare nella stessa sezione critica.
            Future<Integer> second = pool.submit(() -> {
                secondStarted.countDown();

                return runtime.executeExclusive(() -> {
                    secondEntered.set(true);
                    return 2;
                });
            });

            await(secondStarted);

            // Il secondo thread deve restare bloccato.
            assertThrows(
                    TimeoutException.class,
                    () -> second.get(150, TimeUnit.MILLISECONDS)
            );

            assertFalse(secondEntered.get());

            // Liberiamo il primo thread.
            release.countDown();

            assertEquals(1, first.get(5, TimeUnit.SECONDS));
            assertEquals(2, second.get(5, TimeUnit.SECONDS));

            assertTrue(secondEntered.get());

        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void countsWithoutLoss() throws Exception {
        GroupPomodoroRuntime runtime =
                new GroupPomodoroRuntime(10L);

        int[] counter = {0};

        int threads = 4;
        int increments = 100;

        ExecutorService pool =
                Executors.newFixedThreadPool(threads);

        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);

        List<Future<?>> tasks = new ArrayList<>();

        try {
            for (int i = 0; i < threads; i++) {

                tasks.add(pool.submit(() -> {
                    ready.countDown();
                    await(start);

                    for (int j = 0; j < increments; j++) {

                        runtime.executeExclusive(() -> {

                            // Risorsa condivisa non atomica.
                            // Senza sincronizzazione due thread
                            // potrebbero perdere un incremento.
                            int value = counter[0];
                            Thread.yield();
                            counter[0] = value + 1;

                            return null;
                        });
                    }
                }));
            }

            // Avvia contemporaneamente tutti i thread.
            await(ready);
            start.countDown();

            for (Future<?> task : tasks) {
                task.get(5, TimeUnit.SECONDS);
            }

            assertEquals(400, counter[0]);

        } finally {
            start.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void releasesOnError() {
        GroupPomodoroRuntime runtime =
                new GroupPomodoroRuntime(10L);

        // La prima operazione fallisce mentre possiede il semaforo.
        assertThrows(IllegalStateException.class,
                () -> runtime.executeExclusive(() -> {
                    throw new IllegalStateException("Errore simulato");
                })
        );

        // Il semaforo deve essere stato rilasciato.
        assertEquals(
                42,
                runtime.executeExclusive(() -> 42)
        );
    }

    @Test
    void allowsDifferentSessions() throws Exception {
        GroupPomodoroRuntimeRegistry registry =
                new GroupPomodoroRuntimeRegistry();

        GroupPomodoroRuntime firstRuntime =
                registry.getOrCreate(10L);

        GroupPomodoroRuntime secondRuntime =
                registry.getOrCreate(20L);

        ExecutorService pool = Executors.newFixedThreadPool(2);

        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        try {
            Future<Integer> first = pool.submit(() ->
                    firstRuntime.executeExclusive(() -> {
                        entered.countDown();
                        await(release);
                        return 1;
                    })
            );

            await(entered);

            // Un Pomodoro diverso non deve attendere il primo.
            Future<Integer> second = pool.submit(() ->
                    secondRuntime.executeExclusive(() -> 2)
            );

            assertEquals(2, second.get(5, TimeUnit.SECONDS));

            release.countDown();

            assertEquals(1, first.get(5, TimeUnit.SECONDS));

        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }
}
