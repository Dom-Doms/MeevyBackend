package it.domrita.meevy.plan.repository;

import it.domrita.meevy.plan.model.PlanItem;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PlanItemRepository extends JpaRepository<PlanItem, Long> {

    // Recupera tutte le attività del piano.
    List<PlanItem> findAllByPlan_IdOrderByIdAsc(Long planId);

    // Recupera un'attività appartenente al piano indicato.
    Optional<PlanItem> findByIdAndPlan_Id(
            Long itemId,
            Long planId
    );

    // Recupera le attività con scadenza nell'intervallo richiesto.
    // La data iniziale è inclusa, quella finale esclusa.
    @Query("""
            SELECT i
            FROM PlanItem i
            WHERE i.plan.group.id = :groupId
              AND i.dueDate >= :from
              AND i.dueDate < :to
            ORDER BY i.dueDate ASC, i.id ASC
            """)
    List<PlanItem> findDueInRange(
            @Param("groupId") Long groupId,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to
    );

}