
package it.domrita.meevy.pomodoro.group.repository;

import it.domrita.meevy.pomodoro.group.model.GroupPomodoro;
import it.domrita.meevy.calendar.role.PomodoroStatus;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PomodoroRepository
        extends JpaRepository<GroupPomodoro, Long> {

    /*
     * Recupera il Pomodoro associato a un evento,
     * verificando che appartenga al gruppo richiesto.
     */
    Optional<GroupPomodoro> findByEvent_IdAndEvent_Group_Id(
            Long eventId,
            Long groupId
    );

    /*
     * Blocca il Pomodoro per modificare
     * in sicurezza lo stato condiviso.
     *
     * Il Service acquisirà prima il lock sul gruppo
     * e poi quello sull'evento.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT p
        FROM GroupPomodoro p
        WHERE p.event.id = :eventId
          AND p.event.group.id = :groupId
        """)
    Optional<GroupPomodoro> findByIdForUpdate(
            @Param("groupId") Long groupId,
            @Param("eventId") Long eventId
    );

    /*
     * Recupera gli ID delle sessioni in un certo stato.
     *
     * Servirà per individuare i Pomodoro RUNNING
     * da completare quando raggiungono la durata prevista.
     */
    @Query("""
        SELECT p.eventId
        FROM GroupPomodoro p
        WHERE p.status = :status
        ORDER BY p.eventId ASC
        """)
    List<Long> findIdsByStatus(
            @Param("status") PomodoroStatus status,
            Pageable pageable
    );
}
