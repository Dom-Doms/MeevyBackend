package it.domrita.meevy.report.repository;

import it.domrita.meevy.report.model.Report;
import it.domrita.meevy.report.role.ReportRoute;
import it.domrita.meevy.report.role.ReportStatus;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;

public interface ReportRepository
        extends JpaRepository<Report, Long> {

    // Protegge le modifiche concorrenti alla stessa segnalazione.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Report r WHERE r.id = :id")
    Optional<Report> findByIdForUpdate(
            @Param("id") Long id
    );

    // Segnalazioni inviate dall'utente corrente.
    @Query("""
        SELECT r FROM Report r
        WHERE r.reporter.id = :userId
        AND (:status IS NULL OR r.status = :status)
        """)
    Page<Report> searchMine(
            @Param("userId") Long userId,
            @Param("status") ReportStatus status,
            Pageable pageable
    );

    // Segnalazioni gestibili dalla moderazione del gruppo.
    @Query("""
        SELECT r FROM Report r
        WHERE r.group.id = :groupId
        AND r.route IN :routes
        AND (:status IS NULL OR r.status = :status)
        AND (
            r.targetUser IS NULL
            OR r.targetUser.id <> :moderatorId
        )
        """)
    Page<Report> searchGroupQueue(
            @Param("groupId") Long groupId,
            @Param("routes") Collection<ReportRoute> routes,
            @Param("status") ReportStatus status,
            @Param("moderatorId") Long moderatorId,
            Pageable pageable
    );

    // Segnalazioni globali, inoltrate o appartenenti
    // a gruppi che nel frattempo sono stati eliminati.
    @Query("""
        SELECT r FROM Report r
        WHERE (
            r.route = :route
            OR (
                r.group IS NULL
                AND r.groupIdSnapshot IS NOT NULL
            )
        )
        AND (:status IS NULL OR r.status = :status)
        """)
    Page<Report> searchAdminQueue(
            @Param("route") ReportRoute route,
            @Param("status") ReportStatus status,
            Pageable pageable
    );
}