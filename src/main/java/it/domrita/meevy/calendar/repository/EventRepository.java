
package it.domrita.meevy.calendar.repository;

import it.domrita.meevy.calendar.model.GroupCalendarEvent;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface EventRepository
        extends JpaRepository<GroupCalendarEvent, Long> {

    // Recupera un evento appartenente al gruppo. Gli eventi eliminati logicamente non sono visibili.

    Optional<GroupCalendarEvent> findByIdAndGroup_IdAndDeletedAtIsNull(
            Long eventId,
            Long groupId
    );

    // Recupera gli eventi che si sovrappongono all'intervallo richiesto dal calendario.
     // L'inizio è incluso e la fine è esclusa.

    @Query("""
        SELECT e
        FROM GroupCalendarEvent e
        WHERE e.group.id = :groupId
          AND e.deletedAt IS NULL
          AND e.scheduledStartAt < :end
          AND e.scheduledEndAt > :start
        ORDER BY e.scheduledStartAt ASC, e.id ASC
        """)
    List<GroupCalendarEvent> findInRange(
            @Param("groupId") Long groupId,
            @Param("start") Instant start,
            @Param("end") Instant end
    );

    // Blocca l'evento durante operazioni concorrenti, come iscrizioni e modifiche.
//Il Service acquisirà prima il lock sul gruppo.

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT e
        FROM GroupCalendarEvent e
        WHERE e.id = :eventId
          AND e.group.id = :groupId
          AND e.deletedAt IS NULL
        """)
    Optional<GroupCalendarEvent> findByIdForUpdate(
            @Param("groupId") Long groupId,
            @Param("eventId") Long eventId
    );
}
