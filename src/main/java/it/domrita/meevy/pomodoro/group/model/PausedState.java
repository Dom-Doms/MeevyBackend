package it.domrita.meevy.pomodoro.group.model;

import java.time.Instant;

/*
 * Stato PAUSED: il Pomodoro è stato sospeso manualmente.
 *Da questo stato è possibile:
 */
public final class PausedState implements PomodoroState {

    // Riprendere la sessione.
    @Override
    public void resume(GroupPomodoro pomodoro, Instant now) {
        pomodoro.continueFromPause(now);
    }

    //Annullare la sessione.
    @Override
    public void cancel(GroupPomodoro pomodoro, Instant now) {
        pomodoro.abort(now);
    }
}