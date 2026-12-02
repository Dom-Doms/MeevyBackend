package it.domrita.meevy.report.service;
import it.domrita.meevy.admin.service.AdminService;
import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.chat.model.GroupMessage;
import it.domrita.meevy.chat.repository.GroupMessageRepository;
import it.domrita.meevy.group.exception.GroupNotFoundException;
import it.domrita.meevy.group.model.GroupMembership;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.group.repository.GroupMembershipRepository;
import it.domrita.meevy.group.repository.StudyGroupRepository;
import it.domrita.meevy.group.role.GroupRole;
import it.domrita.meevy.group.service.StudyGroupService;
import it.domrita.meevy.report.dto.*;
import it.domrita.meevy.report.model.Report;
import it.domrita.meevy.report.model.ReportHistory;
import it.domrita.meevy.report.repository.ReportHistoryRepository;
import it.domrita.meevy.report.repository.ReportRepository;
import it.domrita.meevy.report.role.*;
import it.domrita.meevy.resource.model.FileResource;
import it.domrita.meevy.resource.repository.FileResourceRepository;
import it.domrita.meevy.user.role.AccountStatus;
import it.domrita.meevy.user.role.PlatformRole;
import it.domrita.meevy.user.model.User;
import it.domrita.meevy.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ReportService {

    private final ReportRepository reportRepository;
    private final ReportHistoryRepository historyRepository;

    private final UserRepository userRepository;
    private final StudyGroupRepository groupRepository;
    private final GroupMembershipRepository membershipRepository;
    private final GroupMessageRepository messageRepository;
    private final FileResourceRepository resourceRepository;

    private final CurrentUserIdProvider currentUserIdProvider;

    // Riutilizziamo l'espulsione già implementata.
    private final StudyGroupService studyGroupService;

    // Riutilizza la gestione amministrativa degli account.
    private final AdminService adminService;

    // --------------------------------------------------
    // CREAZIONE
    // --------------------------------------------------

    @Transactional
    public ReportResponse createReport(CreateReportRequest request) {

        User reporter = getCurrentUser();

        if (request == null || request.targetType() == null) {
            throw badRequest("Tipo di segnalazione obbligatorio.");
        }

        String reason = normalizeRequired(
                request.reason(),
                1500,
                "Motivo non valido."
        );

        ReportTargetType type = request.targetType();
        Long targetId = request.targetId();
        Long groupId = request.groupId();

        StudyGroup group = null;

        if (groupId != null) {

            requirePositive(groupId);

            // Sincronizziamo la verifica dell'appartenenza
            // con eventuali espulsioni o eliminazioni del gruppo.
            group = groupRepository.findByIdForUpdate(groupId)
                    .orElseThrow(() -> new GroupNotFoundException(groupId));

            requireMembership(groupId, reporter.getId());

        } else if (type != ReportTargetType.OTHER) {

            throw badRequest(
                    "Questa segnalazione richiede un gruppo."
            );
        }

        User targetUser = null;
        String targetSummary;

        switch (type) {

            case USER -> {

                requirePositive(targetId);

                GroupMembership targetMembership =
                        membershipRepository
                                .findByGroup_IdAndUser_Id(groupId, targetId)
                                .orElseThrow(() ->
                                        notFound("Membro non trovato."));

                targetUser = targetMembership.getUser();
                targetSummary = "Utente #" + targetUser.getId();
            }

            case MESSAGE -> {

                requirePositive(targetId);

                GroupMessage message = messageRepository
                        .findById(targetId)
                        .orElseThrow(() ->
                                notFound("Messaggio non trovato."));

                if (!message.getGroup().getId().equals(groupId)) {
                    throw notFound("Messaggio non trovato.");
                }

                targetUser = message.getSender();
                targetSummary = truncate(message.getContent(), 500);
            }

            case FILE -> {

                requirePositive(targetId);

                FileResource file = resourceRepository
                        .findByIdAndGroup_Id(targetId, groupId)
                        .orElseThrow(() ->
                                notFound("File non trovato."));

                targetUser = file.getUploadedByUser();

                targetSummary = truncate(
                        "File: " + file.getOriginalFilename(),
                        500
                );
            }

            case GROUP -> {

                if (targetId != null
                        && !targetId.equals(groupId)) {
                    throw badRequest(
                            "Il gruppo segnalato non è valido."
                    );
                }

                targetId = groupId;
                targetSummary = truncate(
                        "Gruppo: " + group.getName(),
                        500
                );
            }

            case OTHER -> {

                if (targetId != null) {
                    throw badRequest(
                            "OTHER non prevede un targetId."
                    );
                }

                targetSummary = "Segnalazione generale";
            }

            default -> throw badRequest(
                    "Tipo di segnalazione non valido."
            );
        }

        // Non è possibile segnalare sé stessi
        // o un contenuto di cui si è autori.
        if (targetUser != null
                && targetUser.getId().equals(reporter.getId())) {

            throw badRequest(
                    "Non puoi segnalare te stesso."
            );
        }

        ReportRoute route = determineRoute(
                type,
                groupId,
                targetUser
        );

        ReportPriority priority =
                route == ReportRoute.ADMIN
                        ? ReportPriority.HIGH
                        : ReportPriority.NORMAL;

        Report report = new Report(
                reporter,
                group,
                type,
                targetId,
                targetUser,
                targetSummary,
                reason,
                route,
                priority
        );

        Report saved = reportRepository.save(report);

        saveHistory(
                saved,
                reporter,
                ReportHistoryAction.CREATED,
                null,
                ReportStatus.OPEN,
                null
        );

        return toResponse(saved);
    }

    // --------------------------------------------------
    // INSTRADAMENTO
    // --------------------------------------------------

    private ReportRoute determineRoute(
            ReportTargetType type,
            Long groupId,
            User targetUser
    ) {

        // Segnalazioni contro un gruppo o problemi generali
        // vengono gestiti dall'amministrazione.
        if (type == ReportTargetType.GROUP
                || type == ReportTargetType.OTHER) {
            return ReportRoute.ADMIN;
        }

        GroupRole targetRole = membershipRepository
                .findByGroup_IdAndUser_Id(
                        groupId,
                        targetUser.getId()
                )
                .map(GroupMembership::getRole)
                .orElse(GroupRole.MEMBER);

        return switch (targetRole) {

            case MEMBER -> ReportRoute.GROUP;

            case MODERATOR -> ReportRoute.OWNER;

            case OWNER -> ReportRoute.ADMIN;
        };
    }

    // --------------------------------------------------
    // CONSULTAZIONE
    // --------------------------------------------------

    @Transactional(readOnly = true)
    public ReportPageResponse getMyReports(
            ReportStatus status,
            int page,
            int size
    ) {

        User currentUser = getCurrentUser();

        Page<Report> result = reportRepository.searchMine(
                currentUser.getId(),
                status,
                createPageable(page, size)
        );

        return toPageResponse(result);
    }

    @Transactional(readOnly = true)
    public ReportPageResponse getGroupReports(
            Long groupId,
            ReportStatus status,
            int page,
            int size
    ) {

        User currentUser = getCurrentUser();

        GroupMembership membership = requireMembership(
                groupId,
                currentUser.getId()
        );

        GroupRole role = membership.getRole();

        if (role == GroupRole.MEMBER) {
            throw forbidden();
        }

        List<ReportRoute> routes =
                role == GroupRole.OWNER
                        ? List.of(
                        ReportRoute.GROUP,
                        ReportRoute.OWNER
                )
                        : List.of(ReportRoute.GROUP);

        Page<Report> result =
                reportRepository.searchGroupQueue(
                        groupId,
                        routes,
                        status,
                        currentUser.getId(),
                        createPageable(page, size)
                );

        return toPageResponse(result);
    }

    @Transactional(readOnly = true)
    public ReportPageResponse getAdminReports(
            ReportStatus status,
            int page,
            int size
    ) {

        User currentUser = getCurrentUser();

        requireAdmin(currentUser);

        Page<Report> result =
                reportRepository.searchAdminQueue(
                        ReportRoute.ADMIN,
                        status,
                        createPageable(page, size)
                );

        return toPageResponse(result);
    }

    @Transactional(readOnly = true)
    public ReportResponse getReport(Long reportId) {

        User currentUser = getCurrentUser();
        Report report = findReport(reportId);

        // L'autore può consultare la propria segnalazione.
        if (!report.getReporter().getId()
                .equals(currentUser.getId())) {

            requireCanHandle(report, currentUser);
        }

        return toResponse(report);
    }

    @Transactional(readOnly = true)
    public List<ReportHistoryResponse> getHistory(Long reportId) {

        User currentUser = getCurrentUser();
        Report report = findReport(reportId);

        // Lo storico interno è riservato ai moderatori
        // autorizzati e agli amministratori competenti.
        requireCanHandle(report, currentUser);

        return historyRepository
                .findByReport_IdOrderByCreatedAtAscIdAsc(reportId)
                .stream()
                .map(this::toHistoryResponse)
                .toList();
    }

    // --------------------------------------------------
    // PRESA IN CARICO
    // --------------------------------------------------

    @Transactional
    public ReportResponse takeInCharge(Long reportId) {

        User moderator = getCurrentUser();
        Report report = lockReport(reportId);

        requireCanHandle(report, moderator);
        // Se il gruppo è stato eliminato, l'amministratore
// può recuperare la segnalazione ancora aperta.
        if (report.getGroup() == null
                && report.getGroupIdSnapshot() != null
                && report.getStatus() != ReportStatus.RESOLVED
                && report.getStatus() != ReportStatus.REJECTED) {

            ReportStatus previous = report.getStatus();

            report.assignOrphanToAdmin(moderator);

            saveHistory(
                    report,
                    moderator,
                    ReportHistoryAction.TAKEN_IN_CHARGE,
                    previous,
                    report.getStatus(),
                    "Riassegnazione dopo l'eliminazione del gruppo."
            );

            return toResponse(report);
        }

        if (report.getStatus() != ReportStatus.OPEN
                && report.getStatus() != ReportStatus.ESCALATED) {

            throw conflict(
                    "La segnalazione non è disponibile."
            );
        }

        ReportStatus previous = report.getStatus();

        report.takeInCharge(moderator);

        saveHistory(
                report,
                moderator,
                ReportHistoryAction.TAKEN_IN_CHARGE,
                previous,
                report.getStatus(),
                null
        );

        return toResponse(report);
    }

    // --------------------------------------------------
    // ESCALATION
    // --------------------------------------------------

    @Transactional
    public ReportResponse escalate(
            Long reportId,
            ReportNoteRequest request
    ) {

        User moderator = getCurrentUser();
        Report report = lockReport(reportId);

        requireCanHandle(report, moderator);

        String note = normalizeRequired(
                request == null ? null : request.note(),
                500,
                "Motivazione obbligatoria."
        );

        if (report.getRoute() == ReportRoute.ADMIN) {
            throw conflict(
                    "La segnalazione è già di competenza amministrativa."
            );
        }

        requireOpenOrAssigned(report, moderator);

        ReportStatus previous = report.getStatus();

        report.escalate();

        saveHistory(
                report,
                moderator,
                ReportHistoryAction.ESCALATED,
                previous,
                report.getStatus(),
                note
        );

        return toResponse(report);
    }

    // --------------------------------------------------
    // RISOLUZIONE
    // --------------------------------------------------

    @Transactional
    public ReportResponse resolve(
            Long reportId,
            ResolveReportRequest request
    ) {

        User moderator = getCurrentUser();
        Report report = lockReport(reportId);

        requireCanHandle(report, moderator);
        requireAssigned(report, moderator);

        if (request == null || request.action() == null) {
            throw badRequest(
                    "Specificare l'azione di risoluzione."
            );
        }

        String note = normalizeRequired(
                request.note(),
                500,
                "Motivazione obbligatoria."
        );

        // La sanzione è facoltativa.
        // Per ora riutilizziamo soltanto l'espulsione
        // del membro già presente in StudyGroupService.
        if (request.action()
                == ReportResolutionAction.REMOVE_MEMBER) {

            if (report.getRoute() == ReportRoute.ADMIN
                    || report.getGroup() == null
                    || report.getTargetUser() == null) {

                throw badRequest(
                        "Espulsione non consentita per questa segnalazione."
                );
            }

            Long groupId = report.getGroup().getId();
            Long targetUserId = report.getTargetUser().getId();

            // StudyGroupService controlla nuovamente i ruoli.
            // Un MODERATOR può espellere solo un MEMBER.
            // Un OWNER può espellere MEMBER e MODERATOR.
            studyGroupService.removeMember(
                    groupId,
                    targetUserId
            );


            saveHistory(
                    report,
                    moderator,
                    ReportHistoryAction.MEMBER_REMOVED,
                    report.getStatus(),
                    report.getStatus(),
                    note
            );

        } else if (request.action() == ReportResolutionAction.BAN_USER) {

            // Il ban è consentito soltanto per segnalazioni
            // amministrative contro utenti o loro messaggi.
            if (report.getRoute() != ReportRoute.ADMIN
                    || report.getTargetUser() == null
                    || (report.getTargetType() != ReportTargetType.USER
                    && report.getTargetType() != ReportTargetType.MESSAGE)) {

                throw badRequest(
                        "Ban non consentito per questa segnalazione."
                );
            }

            requireAdmin(moderator);

            User targetUser = report.getTargetUser();

            // Evita di applicare nuovamente il ban
            // a un account già bloccato.
            if (targetUser.getAccountStatus() != AccountStatus.ACTIVE) {
                throw conflict(
                        "L'account non è attivo."
                );
            }

            // Riutilizza la gestione amministrativa:
            // ban dell'account e revoca dei refresh token.
            adminService.updateUserStatus(
                    targetUser.getId(),
                    AccountStatus.BANNED
            );

            // Registra la sanzione nello storico.
            saveHistory(
                    report,
                    moderator,
                    ReportHistoryAction.USER_BANNED,
                    report.getStatus(),
                    report.getStatus(),
                    note
            );
        }

        ReportStatus previous = report.getStatus();

        report.close(ReportStatus.RESOLVED);

        saveHistory(
                report,
                moderator,
                ReportHistoryAction.RESOLVED,
                previous,
                report.getStatus(),
                note
        );

        return toResponse(report);
    }

    // --------------------------------------------------
    // RIFIUTO
    // --------------------------------------------------

    @Transactional
    public ReportResponse reject(
            Long reportId,
            ReportNoteRequest request
    ) {

        User moderator = getCurrentUser();
        Report report = lockReport(reportId);

        requireCanHandle(report, moderator);
        requireAssigned(report, moderator);

        String note = normalizeRequired(
                request == null ? null : request.note(),
                500,
                "Motivazione obbligatoria."
        );

        ReportStatus previous = report.getStatus();

        report.close(ReportStatus.REJECTED);

        saveHistory(
                report,
                moderator,
                ReportHistoryAction.REJECTED,
                previous,
                report.getStatus(),
                note
        );

        return toResponse(report);
    }

    // --------------------------------------------------
    // AUTORIZZAZIONI
    // --------------------------------------------------

    private void requireCanHandle(
            Report report,
            User currentUser
    ) {

        Long userId = currentUser.getId();

        // Nessuno può moderare una segnalazione
        // che riguarda direttamente sé stesso.
        if (report.getTargetUser() != null
                && report.getTargetUser().getId().equals(userId)) {
            throw forbidden();
        }

        // Segnalazioni globali o rimaste senza gruppo.
        if (report.getRoute() == ReportRoute.ADMIN
                || report.getGroup() == null) {

            requireAdmin(currentUser);
            return;
        }

        Long groupId = report.getGroup().getId();

        GroupMembership membership = requireMembership(
                groupId,
                userId
        );

        GroupRole role = membership.getRole();

        if (role == GroupRole.OWNER) {

            if (report.getRoute() == ReportRoute.GROUP
                    || report.getRoute() == ReportRoute.OWNER) {
                return;
            }

            throw forbidden();
        }

        if (role == GroupRole.MODERATOR
                && report.getRoute() == ReportRoute.GROUP) {

            // Controlliamo anche il ruolo attuale dell'utente
            // segnalato, per non permettere a un moderatore
            // di giudicare un altro moderatore.
            if (report.getTargetUser() != null) {

                GroupRole targetRole = membershipRepository
                        .findByGroup_IdAndUser_Id(
                                groupId,
                                report.getTargetUser().getId()
                        )
                        .map(GroupMembership::getRole)
                        .orElse(GroupRole.MEMBER);

                if (targetRole != GroupRole.MEMBER) {
                    throw forbidden();
                }
            }

            return;
        }

        throw forbidden();
    }

    private void requireAdmin(User user) {

        if (user.getPlatformRole() != PlatformRole.ADMIN
                || user.getAccountStatus() != AccountStatus.ACTIVE) {

            throw forbidden();
        }
    }

    private void requireAssigned(
            Report report,
            User moderator
    ) {

        if (report.getStatus() != ReportStatus.IN_PROGRESS
                || report.getAssignedTo() == null
                || !report.getAssignedTo().getId()
                .equals(moderator.getId())) {

            throw conflict(
                    "La segnalazione deve essere presa in carico da te."
            );
        }
    }

    private void requireOpenOrAssigned(
            Report report,
            User moderator
    ) {

        if (report.getStatus() == ReportStatus.OPEN) {
            return;
        }

        if (report.getStatus() == ReportStatus.IN_PROGRESS) {
            requireAssigned(report, moderator);
            return;
        }

        throw conflict(
                "La segnalazione non può essere inoltrata."
        );
    }

    private GroupMembership requireMembership(
            Long groupId,
            Long userId
    ) {

        return membershipRepository
                .findByGroup_IdAndUser_Id(groupId, userId)
                .orElseThrow(() ->
                        new GroupNotFoundException(groupId));
    }

    private User getCurrentUser() {

        Long userId = currentUserIdProvider.getCurrentUserId();

        return userRepository.findById(userId)
                .filter(user ->
                        user.getAccountStatus() == AccountStatus.ACTIVE
                )
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Utente non autenticato o non attivo."
                        ));
    }

    // --------------------------------------------------
    // SUPPORTO
    // --------------------------------------------------

    private Report findReport(Long id) {

        return reportRepository.findById(id)
                .orElseThrow(() ->
                        notFound("Segnalazione non trovata."));
    }

    private Report lockReport(Long id) {

        return reportRepository.findByIdForUpdate(id)
                .orElseThrow(() ->
                        notFound("Segnalazione non trovata."));
    }

    private void saveHistory(
            Report report,
            User actor,
            ReportHistoryAction action,
            ReportStatus previousStatus,
            ReportStatus newStatus,
            String note
    ) {

        historyRepository.save(
                new ReportHistory(
                        report,
                        actor,
                        action,
                        previousStatus,
                        newStatus,
                        note
                )
        );
    }

    private Pageable createPageable(int page, int size) {

        if (page < 0 || size < 1 || size > 50) {
            throw badRequest(
                    "Parametri di paginazione non validi."
            );
        }

        return PageRequest.of(
                page,
                size,
                Sort.by(
                        Sort.Order.desc("createdAt"),
                        Sort.Order.desc("id")
                )
        );
    }

    private String normalizeRequired(
            String value,
            int maxLength,
            String error
    ) {

        if (value == null) {
            throw badRequest(error);
        }

        String normalized = value.strip();

        if (normalized.isBlank()
                || normalized.length() > maxLength) {
            throw badRequest(error);
        }

        return normalized;
    }

    private void requirePositive(Long id) {

        if (id == null || id <= 0) {
            throw badRequest(
                    "Identificativo non valido."
            );
        }
    }

    private String truncate(String value, int maxLength) {

        if (value.length() <= maxLength) {
            return value;
        }

        return value.substring(0, maxLength);
    }

    private ReportPageResponse toPageResponse(
            Page<Report> page
    ) {

        return new ReportPageResponse(
                page.getContent()
                        .stream()
                        .map(this::toResponse)
                        .toList(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.getNumber(),
                page.getSize()
        );
    }

    private ReportResponse toResponse(Report report) {

        return new ReportResponse(
                report.getId(),
                report.getReporter().getId(),
                report.getGroupIdSnapshot(),
                report.getGroupNameSnapshot(),
                report.getTargetType(),
                report.getTargetId(),

                report.getTargetUser() == null
                        ? null
                        : report.getTargetUser().getId(),

                report.getTargetSummary(),
                report.getReason(),
                report.getStatus(),
                report.getRoute(),
                report.getPriority(),

                report.getAssignedTo() == null
                        ? null
                        : report.getAssignedTo().getId(),

                report.getCreatedAt(),
                report.getUpdatedAt(),
                report.getClosedAt()
        );
    }

    private ReportHistoryResponse toHistoryResponse(
            ReportHistory history
    ) {

        return new ReportHistoryResponse(
                history.getId(),
                history.getActor().getId(),
                history.getAction(),
                history.getPreviousStatus(),
                history.getNewStatus(),
                history.getNote(),
                history.getCreatedAt()
        );
    }

    private ResponseStatusException badRequest(String message) {

        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                message
        );
    }

    private ResponseStatusException notFound(String message) {

        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                message
        );
    }

    private ResponseStatusException conflict(String message) {

        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                message
        );
    }

    private ResponseStatusException forbidden() {

        return new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Non hai i permessi per gestire questa segnalazione."
        );
    }
}