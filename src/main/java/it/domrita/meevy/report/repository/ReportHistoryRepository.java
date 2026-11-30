package it.domrita.meevy.report.repository;

import it.domrita.meevy.report.model.ReportHistory;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReportHistoryRepository
        extends JpaRepository<ReportHistory, Long> {

    // Storico completo dal meno recente al più recente.
    List<ReportHistory>
    findByReport_IdOrderByCreatedAtAscIdAsc(Long reportId);
}