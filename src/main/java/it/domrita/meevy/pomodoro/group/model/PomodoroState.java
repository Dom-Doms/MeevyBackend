package it.domrita.meevy.pomodoro.group.model;
import java.time.Instant;

/*Interfaccia del pattern State.
 * Definiamo le operazioni che possono essere richieste da una sessione Pomodoro condivisa.
 */
public interface PomodoroState {

    default void start(GroupPomodoro pomodoro, Instant now) {
        throw new IllegalStateException(
                "Impossibile avviare il Pomodoro nello stato "
                        + pomodoro.getStatus()
        );
    }

    default void pause(GroupPomodoro pomodoro, Instant now) {
        throw new IllegalStateException(
                "Impossibile sospendere il Pomodoro nello stato "
                        + pomodoro.getStatus()
        );
    }

    default void resume(GroupPomodoro pomodoro, Instant now) {
        throw new IllegalStateException(
                "Impossibile riprendere il Pomodoro nello stato "
                        + pomodoro.getStatus()
        );
    }

    default void cancel(GroupPomodoro pomodoro, Instant now) {
        throw new IllegalStateException(
                "Impossibile annullare il Pomodoro nello stato "
                        + pomodoro.getStatus()
        );
    }

    //Controlla se la sessione deve terminare automaticamente. Negli stati che non avanzano nel tempo non fa nulla.
    default boolean finishIfExpired(GroupPomodoro pomodoro, Instant now) {
        return false;
    }
}