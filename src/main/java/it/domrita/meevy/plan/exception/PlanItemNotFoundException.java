package it.domrita.meevy.plan.exception;

public class PlanItemNotFoundException extends RuntimeException {

    public PlanItemNotFoundException(Long itemId) {

        super(
                "Attività del piano non trovata: "
                        + itemId
        );
    }
}