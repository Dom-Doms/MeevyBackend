package it.domrita.meevy.calendar.exception;

public class EventNotFoundException extends RuntimeException {

    public EventNotFoundException(Long eventId) {
        super("Evento non trovato: " + eventId);
    }
}