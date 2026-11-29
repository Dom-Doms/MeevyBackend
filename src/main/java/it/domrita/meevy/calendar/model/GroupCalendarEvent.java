
package it.domrita.meevy.calendar.model;

import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.user.model.User;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "group_calendar_event")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GroupCalendarEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Gruppo proprietario dell'evento.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    private StudyGroup group;

    // Utente che ha creato l'evento.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by_user_id", nullable = false)
    private User creator;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EventType type;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(length = 1000)
    private String description;

    @Column(length = 255)
    private String location;

    @Column(name = "scheduled_start_at", nullable = false)
    private Instant scheduledStartAt;

    @Column(name = "scheduled_end_at", nullable = false)
    private Instant scheduledEndAt;

    @Column(name = "participant_limit")
    private Integer participantLimit;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    // Eliminazione logica: l'evento resta nel database.
    @Column(name = "deleted_at")
    private Instant deletedAt;

    // Previene aggiornamenti concorrenti non controllati.
    @Version
    @Column(nullable = false)
    private Long version;

    /*
     * Crea un evento associato a un gruppo.
     *
     * Le Strategy gestiranno le operazioni
     * specifiche dei diversi tipi.
     */
    public GroupCalendarEvent(
            StudyGroup group,
            User creator,
            EventType type,
            String title,
            String description,
            String location,
            Instant scheduledStartAt,
            Instant scheduledEndAt,
            Integer participantLimit
    ) {
        this.group = Objects.requireNonNull(group);
        this.creator = Objects.requireNonNull(creator);
        this.type = Objects.requireNonNull(type);

        updateDetails(
                title,
                description,
                location,
                scheduledStartAt,
                scheduledEndAt,
                participantLimit
        );
    }

    /*
     * Modifica i dati dell'evento.
     *
     * Il Service controllerà che l'utente
     * sia autorizzato e che l'evento sia modificabile.
     */
    public void updateDetails(
            String title,
            String description,
            String location,
            Instant scheduledStartAt,
            Instant scheduledEndAt,
            Integer participantLimit
    ) {
        if (isDeleted()) {
            throw new IllegalStateException(
                    "L'evento è stato eliminato."
            );
        }

        validate(
                title,
                description,
                location,
                scheduledStartAt,
                scheduledEndAt,
                participantLimit
        );

        this.title = title.trim();
        this.description = description;
        this.location = location == null ? null : location.trim();
        this.scheduledStartAt = scheduledStartAt;
        this.scheduledEndAt = scheduledEndAt;
        this.participantLimit = participantLimit;
    }

    /*
     * Verifica le invarianti comuni e quelle
     * dipendenti dal tipo di evento.
     */
    private void validate(
            String title,
            String description,
            String location,
            Instant start,
            Instant end,
            Integer limit
    ) {
        if (title == null || title.isBlank()
                || title.trim().length() > 150) {
            throw new IllegalArgumentException(
                    "Titolo dell'evento non valido."
            );
        }

        if (description != null && description.length() > 1000) {
            throw new IllegalArgumentException(
                    "Descrizione troppo lunga."
            );
        }

        if (start == null || end == null || !end.isAfter(start)) {
            throw new IllegalArgumentException(
                    "L'orario di fine deve essere successivo all'inizio."
            );
        }

        if (location != null
                && (location.isBlank() || location.length() > 255)) {
            throw new IllegalArgumentException(
                    "Luogo non valido."
            );
        }

        switch (type) {

            case EVENT -> {
                if (limit != null) {
                    throw new IllegalArgumentException(
                            "Un evento generico non prevede partecipanti."
                    );
                }
            }

            case IN_PRESENCE_SESSION -> {
                if (location == null || location.isBlank()) {
                    throw new IllegalArgumentException(
                            "Il luogo è obbligatorio."
                    );
                }

                requirePositiveLimit(limit);
            }

            case POMODORO_SESSION -> {
                if (location != null) {
                    throw new IllegalArgumentException(
                            "Il Pomodoro non prevede un luogo."
                    );
                }

                requirePositiveLimit(limit);
            }
        }
    }

    private void requirePositiveLimit(Integer limit) {
        if (limit == null || limit <= 0) {
            throw new IllegalArgumentException(
                    "Il limite partecipanti deve essere positivo."
            );
        }
    }

    /*
     * Rimozione logica.
     * Il controllo dei permessi spetta al Service.
     */
    public void delete(Instant now) {
        Objects.requireNonNull(now);

        if (!isDeleted()) {
            this.deletedAt = now;
        }
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    @PrePersist
    private void onCreate() {
        Instant now = Instant.now();

        if (createdAt == null) {
            createdAt = now;
        }

        updatedAt = now;
    }

    @PreUpdate
    private void onUpdate() {
        updatedAt = Instant.now();
    }
}
