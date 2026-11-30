package it.domrita.meevy.pomodoro.group.model;
import java.time.Instant;

public final class ReadyState implements PomodoroState {

    @Override
    public void start(GroupPomodoro pomodoro, Instant now) {
        pomodoro.begin(now);
    }

    @Override
    public void cancel(GroupPomodoro pomodoro, Instant now) {
        pomodoro.abort(now);
    }
}