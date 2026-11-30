package it.domrita.meevy.pomodoro.group.model;
import java.time.Instant;

/*Stato RUNNING: il Pomodoro è in esecuzione
 * Da questo stato è possibile:
 */
public final class RunningState implements PomodoroState {

    //Sospendere la sessione.
    @Override
    public void pause(GroupPomodoro pomodoro, Instant now) {
        pomodoro.suspend(now);
    }

    //Annullare la sessione.
    @Override
    public void cancel(GroupPomodoro pomodoro, Instant now) {
        pomodoro.abort(now);
    }

    //Completare automaticamente la sessione quando il tempo è finito
    @Override
    public boolean finishIfExpired(GroupPomodoro pomodoro, Instant now) {
        return pomodoro.finishIfExpired(now);
    }
}