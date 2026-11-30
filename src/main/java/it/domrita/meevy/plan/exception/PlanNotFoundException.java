package it.domrita.meevy.plan.exception;

public class PlanNotFoundException extends RuntimeException {

    public PlanNotFoundException(Long groupId) {

        super(
                "Piano di studio non trovato per il gruppo: "
                        + groupId
        );
    }
}