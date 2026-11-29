
package it.domrita.meevy.calendar.repository;

import it.domrita.meevy.calendar.model.GroupEventParticipant;
import it.domrita.meevy.calendar.model.ParticipantId;
import it.domrita.meevy.calendar.role.ParticipantStatus;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ParticipantRepository
        extends JpaRepository<GroupEventParticipant, ParticipantId> {

    //Cerca la partecipazione di un utente a una specifica sessione.

     //Include anche partecipazioni LEFT e REMOVED,così possiamo gestire un eventuale rientro.

    Optional<GroupEventParticipant> findByEvent_IdAndUser_Id(
            Long eventId,
            Long userId
    );

    // Recupera i partecipanti con lo stato richiesto.

    List<GroupEventParticipant> findAllByEvent_IdAndStatusOrderByJoinedAtAsc(
            Long eventId,
            ParticipantStatus status
    );

    // Conta i partecipanti in un determinato stato.Per i posti occupati il Service utilizzerà JOINED.

    long countByEvent_IdAndStatus(
            Long eventId,
            ParticipantStatus status
    );

    //Recupera le partecipazioni di un utente all'interno di uno specifico gruppo.

     // Utile quando l'utente abbandona il gruppo oppure viene espulso.

    @Query("""
        SELECT p
        FROM GroupEventParticipant p
        WHERE p.event.group.id = :groupId
          AND p.user.id = :userId
          AND p.status = :status
        ORDER BY p.event.id ASC
        """)
    List<GroupEventParticipant> findByGroupAndUserAndStatus(
            @Param("groupId") Long groupId,
            @Param("userId") Long userId,
            @Param("status") ParticipantStatus status
    );
}
