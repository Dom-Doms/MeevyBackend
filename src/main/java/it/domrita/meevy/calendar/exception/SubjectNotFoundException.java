package it.domrita.meevy.calendar.exception;

public class SubjectNotFoundException extends RuntimeException {

    public SubjectNotFoundException(Long subjectId) {
        super("Materia non trovata: " + subjectId );
    }
}
