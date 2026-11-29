
package it.domrita.meevy.calendar.role;

/*
 * Stato persistente del Pomodoro di gruppo.
 *
 * Il comportamento delle transizioni verrà
 * implementato successivamente con State.
 */
public enum PomodoroStatus {

    READY,
    RUNNING,
    PAUSED,
    COMPLETED,
    CANCELLED

}
