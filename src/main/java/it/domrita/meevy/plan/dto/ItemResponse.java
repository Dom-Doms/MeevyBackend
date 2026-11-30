package it.domrita.meevy.plan.dto;

import it.domrita.meevy.plan.model.PlanItem;

import java.time.Instant;
import java.time.LocalDate;

public record ItemResponse(

        Long id,

        Long planId,

        Long createdByUserId,

        String text,

        LocalDate dueDate,

        boolean completed,

        Instant createdAt,

        Instant updatedAt

) {

    public static ItemResponse from(PlanItem item) {

        return new ItemResponse(
                item.getId(),
                item.getPlan().getId(),
                item.getCreator().getId(),
                item.getText(),
                item.getDueDate(),
                item.isCompleted(),
                item.getCreatedAt(),
                item.getUpdatedAt()
        );
    }
}