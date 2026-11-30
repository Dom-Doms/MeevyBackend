package it.domrita.meevy.plan.dto;

import it.domrita.meevy.plan.model.GroupPlan;

import java.time.Instant;

public record PlanResponse(

        Long id,

        Long groupId,

        Long createdByUserId,

        String title,

        Instant createdAt,

        Instant updatedAt

) {

    public static PlanResponse from(GroupPlan plan) {

        return new PlanResponse(
                plan.getId(),
                plan.getGroup().getId(),
                plan.getCreator().getId(),
                plan.getTitle(),
                plan.getCreatedAt(),
                plan.getUpdatedAt()
        );
    }
}