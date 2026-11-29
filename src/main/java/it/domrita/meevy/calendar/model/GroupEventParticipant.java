
package it.domrita.meevy.calendar.model;

import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.calendar.role.ParticipantStatus;
import it.domrita.meevy.user.model.User;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "group_event_participant")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GroupEventParticipant {

    @EmbeddedId
    private ParticipantId id;

    // Sessione alla quale partecipa l'utente.
    @MapsId("eventId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private GroupCalendarEvent event;

    // Utente partecipante.
    @MapsId("userId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private ParticipantStatus status;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    @Column(name = "left_at")
    private Instant leftAt;

    /*
     * Iscrive un utente a una sessione.
     *
     * Evento e utente devono essere già persistiti.
     */
    public GroupEventParticipant(
            GroupCalendarEvent event,
            User user,
            Instant now
    ) {
        this.event = Objects.requireNonNull(event);
        this.user = Objects.requireNonNull(user);
        Objects.requireNonNull(now);

        if (event.getType() == EventType.EVENT) {
            throw new IllegalArgumentException(
                    "Gli eventi generici non prevedono iscrizioni."
            );
        }

        if (event.getId() == null || user.getId() == null) {
            throw new IllegalArgumentException(
                    "Evento e utente devono essere già salvati."
            );
        }

        this.id = new ParticipantId(
                event.getId(),
                user.getId()
        );

        this.status = ParticipantStatus.JOINED;
        this.joinedAt = now;
    }

    /*
     * L'utente lascia volontariamente la sessione.
     */
    public void leave(Instant now) {
        requireJoined();
        validateExitTime(now);

        this.status = ParticipantStatus.LEFT;
        this.leftAt = now;
    }

    /*
     * Rimozione della partecipazione, ad esempio
     * quando un utente viene espulso dal gruppo.
     */
    public void remove(Instant now) {
        requireJoined();
        validateExitTime(now);

        this.status = ParticipantStatus.REMOVED;
        this.leftAt = now;
    }

    /*
     * Permette a chi è uscito di iscriversi nuovamente.
     * I controlli su membership, capacità e stato
     * della sessione saranno responsabilità del Service.
     */
    // Permette di reiscriversi soltanto a chi ha lasciato
// volontariamente la sessione.

    public void rejoin(Instant now) {
        Objects.requireNonNull(now);

        if (status != ParticipantStatus.LEFT) {
            throw new IllegalStateException(
                    "Solo chi ha lasciato volontariamente la sessione può reiscriversi."
            );
        }

        this.status = ParticipantStatus.JOINED;
        this.joinedAt = now;
        this.leftAt = null;
    }

    private void requireJoined() {
        if (status != ParticipantStatus.JOINED) {
            throw new IllegalStateException(
                    "L'utente non partecipa alla sessione."
            );
        }
    }

    private void validateExitTime(Instant now) {
        Objects.requireNonNull(now);

        if (now.isBefore(joinedAt)) {
            throw new IllegalArgumentException(
                    "L'uscita non può precedere l'iscrizione."
            );
        }
    }

    public boolean isJoined() {
        return status == ParticipantStatus.JOINED;
    }
}
