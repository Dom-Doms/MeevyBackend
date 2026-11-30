package it.domrita.meevy.plan.repository;

import it.domrita.meevy.plan.model.GroupPlan;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PlanRepository extends JpaRepository<GroupPlan, Long> {

    // Recupera il piano condiviso di un gruppo.
    Optional<GroupPlan> findByGroup_Id(Long groupId);

}