package it.domrita.meevy.report.model;

import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.report.role.*;
import it.domrita.meevy.user.model.User;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "report")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Report {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Utente che ha inviato la segnalazione.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporter_user_id", nullable = false)
    private User reporter;

    // Il gruppo può essere eliminato senza cancellare
    // lo storico delle segnalazioni.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "group_id")
    private StudyGroup group;

    // Conserviamo l'identità originale del gruppo.
    @Column(name = "group_id_snapshot")
    private Long groupIdSnapshot;

    @Column(name = "group_name_snapshot", length = 150)
    private String groupNameSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 20)
    private ReportTargetType targetType;

    // Identificativo del contenuto segnalato.
    @Column(name = "target_id")
    private Long targetId;

    // Utente responsabile del contenuto, se presente.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_user_id")
    private User targetUser;

    // Una copia sintetica del contenuto permette
    // di consultare la segnalazione anche se viene eliminato.
    @Column(name = "target_summary", nullable = false, length = 500)
    private String targetSummary;

    @Column(nullable = false, length = 1500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReportStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReportRoute route;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReportPriority priority;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_to_user_id")
    private User assignedTo;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    public Report(
            User reporter,
            StudyGroup group,
            ReportTargetType targetType,
            Long targetId,
            User targetUser,
            String targetSummary,
            String reason,
            ReportRoute route,
            ReportPriority priority
    ) {
        this.reporter = Objects.requireNonNull(reporter);
        this.group = group;

        this.groupIdSnapshot =
                group == null ? null : group.getId();

        this.groupNameSnapshot =
                group == null ? null : group.getName();

        this.targetType = Objects.requireNonNull(targetType);
        this.targetId = targetId;
        this.targetUser = targetUser;
        this.targetSummary =
                Objects.requireNonNull(targetSummary);
        this.reason = Objects.requireNonNull(reason);
        this.route = Objects.requireNonNull(route);
        this.priority = Objects.requireNonNull(priority);

        this.status = ReportStatus.OPEN;
    }

    @PrePersist
    private void onCreate() {
        Instant now = Instant.now();

        if (createdAt == null) {
            createdAt = now;
        }

        if (updatedAt == null) {
            updatedAt = now;
        }
    }

    // Il moderatore prende in carico la segnalazione.
    public void takeInCharge(User moderator) {
        if (status != ReportStatus.OPEN
                && status != ReportStatus.ESCALATED) {
            throw new IllegalStateException(
                    "La segnalazione non può essere presa in carico."
            );
        }

        this.assignedTo = Objects.requireNonNull(moderator);
        this.status = ReportStatus.IN_PROGRESS;
        this.updatedAt = Instant.now();
    }

    // Inoltra la segnalazione all'amministrazione.
    public void escalate() {
        if (route == ReportRoute.ADMIN
                || status == ReportStatus.RESOLVED
                || status == ReportStatus.REJECTED) {
            throw new IllegalStateException(
                    "La segnalazione non può essere inoltrata."
            );
        }

        this.route = ReportRoute.ADMIN;
        this.status = ReportStatus.ESCALATED;
        this.priority = ReportPriority.HIGH;
        this.assignedTo = null;
        this.updatedAt = Instant.now();
    }

    // Chiude la segnalazione con un esito definitivo.
    public void close(ReportStatus finalStatus) {
        if (status != ReportStatus.IN_PROGRESS) {
            throw new IllegalStateException(
                    "La segnalazione deve essere presa in carico."
            );
        }

        if (finalStatus != ReportStatus.RESOLVED
                && finalStatus != ReportStatus.REJECTED) {
            throw new IllegalArgumentException(
                    "Stato finale non consentito."
            );
        }

        this.status = finalStatus;
        this.closedAt = Instant.now();
        this.updatedAt = closedAt;
    }
    // Permette all'amministratore di recuperare una segnalazione
// rimasta senza gruppo mentre era ancora in lavorazione.
    public void assignOrphanToAdmin(User admin) {

        if (group != null
                || groupIdSnapshot == null
                || status == ReportStatus.RESOLVED
                || status == ReportStatus.REJECTED) {

            throw new IllegalStateException(
                    "La segnalazione non può essere riassegnata."
            );
        }

        this.route = ReportRoute.ADMIN;
        this.priority = ReportPriority.HIGH;
        this.assignedTo = Objects.requireNonNull(admin);
        this.status = ReportStatus.IN_PROGRESS;
        this.updatedAt = Instant.now();
    }
}