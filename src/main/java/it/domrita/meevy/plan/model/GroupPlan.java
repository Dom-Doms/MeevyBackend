package it.domrita.meevy.plan.model;

import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.user.model.User;

import jakarta.persistence.*;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "group_plan")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GroupPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Gruppo proprietario del piano.
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "group_id",
            nullable = false,
            unique = true
    )
    private StudyGroup group;

    // Utente che ha creato il piano.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "created_by_user_id",
            nullable = false
    )
    private User creator;

    @Column(nullable = false, length = 150)
    private String title;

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

    public GroupPlan(
            StudyGroup group,
            User creator,
            String title
    ) {
        this.group = Objects.requireNonNull(group);
        this.creator = Objects.requireNonNull(creator);

        updateTitle(title);
    }

    // Modifica il titolo del piano.
    public void updateTitle(String title) {

        if (title == null
                || title.isBlank()
                || title.trim().length() > 150) {

            throw new IllegalArgumentException(
                    "Titolo del piano non valido."
            );
        }

        this.title = title.trim();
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