package it.domrita.meevy.plan.model;

import it.domrita.meevy.user.model.User;

import jakarta.persistence.*;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

@Entity
@Table(name = "group_plan_item")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlanItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Piano a cui appartiene l'attività.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    private GroupPlan plan;

    // Utente che ha aggiunto l'attività.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "created_by_user_id",
            nullable = false
    )
    private User creator;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String text;

    // Se null, l'attività non compare nel calendario.
    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(nullable = false)
    private boolean completed;

    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private Long version;

    public PlanItem(
            GroupPlan plan,
            User creator,
            String text,
            LocalDate dueDate
    ) {
        this.plan = Objects.requireNonNull(plan);
        this.creator = Objects.requireNonNull(creator);

        updateDetails(text, dueDate);

        this.completed = false;
    }

    // Modifica il testo e la scadenza dell'attività.
    public void updateDetails(
            String text,
            LocalDate dueDate
    ) {

        if (text == null
                || text.isBlank()
                || text.length() > 1000) {

            throw new IllegalArgumentException(
                    "Testo dell'attività non valido."
            );
        }

        this.text = text.trim();
        this.dueDate = dueDate;
    }

    // Spunta o deseleziona l'attività.
    public void setCompleted(boolean completed) {
        this.completed = completed;
    }

    @PrePersist
    private void onCreate() {

        Instant now = Instant.now();

        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    private void onUpdate() {
        updatedAt = Instant.now();
    }
}