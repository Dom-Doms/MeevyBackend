package it.domrita.meevy.report.service;

import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.chat.repository.GroupMessageRepository;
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
import it.domrita.meevy.resource.repository.FileResourceRepository;
import it.domrita.meevy.user.role.PlatformRole;
import it.domrita.meevy.user.model.User;
import it.domrita.meevy.user.repository.UserRepository;
import it.domrita.meevy.admin.service.AdminService;
import it.domrita.meevy.user.role.AccountStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    @Mock private ReportRepository reportRepository;
    @Mock private ReportHistoryRepository historyRepository;
    @Mock private UserRepository userRepository;
    @Mock private StudyGroupRepository groupRepository;
    @Mock private GroupMembershipRepository membershipRepository;
    @Mock private GroupMessageRepository messageRepository;
    @Mock private FileResourceRepository resourceRepository;
    @Mock private CurrentUserIdProvider currentUserIdProvider;
    @Mock private StudyGroupService studyGroupService;
    @Mock private AdminService adminService;

    @InjectMocks
    private ReportService service;

    private User reporter;
    private User target;
    private User moderator;
    private User admin;
    private StudyGroup group;

    @BeforeEach
    void setUp() {
        reporter = user(1L);
        target = user(2L);
        moderator = user(3L);
        admin = user(5L);

        ReflectionTestUtils.setField(
                admin, "platformRole", PlatformRole.ADMIN
        );

        group = new StudyGroup("Java", "Studio");
        ReflectionTestUtils.setField(group, "id", 10L);
    }

    // Fixture riutilizzabili: nessun database reale.
    private User user(long id) {
        User user = new User(
                "user" + id + "@example.com",
                "hash",
                "Mario",
                "Rossi"
        );
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private void current(User user) {
        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(user.getId());

        when(userRepository.findById(user.getId()))
                .thenReturn(Optional.of(user));
    }

    private void member(User user, GroupRole role) {
        when(membershipRepository.findByGroup_IdAndUser_Id(
                10L, user.getId()
        )).thenReturn(Optional.of(
                new GroupMembership(group, user, role)
        ));
    }

    private void reporterInGroup() {
        current(reporter);

        when(groupRepository.findByIdForUpdate(10L))
                .thenReturn(Optional.of(group));

        member(reporter, GroupRole.MEMBER);
    }

    private void saveReport() {
        when(reportRepository.save(any(Report.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private Report newReport(ReportRoute route) {
        Report report = new Report(
                reporter,
                group,
                ReportTargetType.USER,
                2L,
                target,
                "Utente #2",
                "Insulti",
                route,
                route == ReportRoute.ADMIN
                        ? ReportPriority.HIGH
                        : ReportPriority.NORMAL
        );

        ReflectionTestUtils.setField(report, "id", 90L);
        return report;
    }

    private void locked(Report report) {
        when(reportRepository.findByIdForUpdate(90L))
                .thenReturn(Optional.of(report));
    }

    private void canModerate() {
        current(moderator);
        member(moderator, GroupRole.MODERATOR);
        member(target, GroupRole.MEMBER);
    }

    private void assertStatus(HttpStatus status, Executable action) {
        ResponseStatusException error = assertThrows(
                ResponseStatusException.class, action
        );

        assertEquals(status, error.getStatusCode());
    }

    // CREAZIONE

    @Test
    void routesMember() {
        reporterInGroup();
        member(target, GroupRole.MEMBER);
        saveReport();

        ReportResponse result = service.createReport(
                new CreateReportRequest(
                        ReportTargetType.USER,
                        10L,
                        2L,
                        "Insulti"
                )
        );

        assertEquals(ReportRoute.GROUP, result.route());
        assertEquals(ReportStatus.OPEN, result.status());

        verify(historyRepository).save(any(ReportHistory.class));
    }

    @Test
    void routesOwner() {
        reporterInGroup();
        member(target, GroupRole.OWNER);
        saveReport();

        ReportResponse result = service.createReport(
                new CreateReportRequest(
                        ReportTargetType.USER,
                        10L,
                        2L,
                        "Abuso"
                )
        );

        assertEquals(ReportRoute.ADMIN, result.route());
        assertEquals(ReportPriority.HIGH, result.priority());
    }

    @Test
    void createsGeneral() {
        current(reporter);
        saveReport();

        ReportResponse result = service.createReport(
                new CreateReportRequest(
                        ReportTargetType.OTHER,
                        null,
                        null,
                        "Problema generale"
                )
        );

        assertEquals(ReportRoute.ADMIN, result.route());
        assertNull(result.groupId());
    }

    @Test
    void blocksSelfReport() {
        reporterInGroup();

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> service.createReport(
                        new CreateReportRequest(
                                ReportTargetType.USER,
                                10L,
                                1L,
                                "Autosegnalazione"
                        )
                )
        );
    }

    // PERMESSI

    @Test
    void blocksMemberQueue() {
        current(reporter);
        member(reporter, GroupRole.MEMBER);

        assertStatus(
                HttpStatus.FORBIDDEN,
                () -> service.getGroupReports(10L, null, 0, 10)
        );
    }

    @Test
    void blocksTarget() {
        current(target);
        locked(newReport(ReportRoute.GROUP));

        assertStatus(
                HttpStatus.FORBIDDEN,
                () -> service.takeInCharge(90L)
        );
    }

    // GESTIONE

    @Test
    void takesReport() {
        canModerate();
        locked(newReport(ReportRoute.GROUP));

        ReportResponse result = service.takeInCharge(90L);

        assertEquals(ReportStatus.IN_PROGRESS, result.status());
        assertEquals(3L, result.assignedToUserId());
    }

    @Test
    void escalatesReport() {
        canModerate();
        locked(newReport(ReportRoute.GROUP));

        ReportResponse result = service.escalate(
                90L,
                new ReportNoteRequest("Caso grave")
        );

        assertEquals(ReportStatus.ESCALATED, result.status());
        assertEquals(ReportRoute.ADMIN, result.route());
        assertNull(result.assignedToUserId());
    }

    @Test
    void resolvesReport() {
        Report report = newReport(ReportRoute.GROUP);
        report.takeInCharge(moderator);

        canModerate();
        locked(report);

        ReportResponse result = service.resolve(
                90L,
                new ResolveReportRequest(
                        ReportResolutionAction.NONE,
                        "Problema chiarito"
                )
        );

        assertEquals(ReportStatus.RESOLVED, result.status());
        assertNotNull(result.closedAt());

        verifyNoInteractions(studyGroupService);
    }

    @Test
    void removesMember() {
        Report report = newReport(ReportRoute.GROUP);
        report.takeInCharge(moderator);

        canModerate();
        locked(report);

        ReportResponse result = service.resolve(
                90L,
                new ResolveReportRequest(
                        ReportResolutionAction.REMOVE_MEMBER,
                        "Violazioni ripetute"
                )
        );

        assertEquals(ReportStatus.RESOLVED, result.status());

        verify(studyGroupService).removeMember(10L, 2L);

        ArgumentCaptor<ReportHistory> captor =
                ArgumentCaptor.forClass(ReportHistory.class);

        verify(historyRepository, times(2))
                .save(captor.capture());

        assertEquals(
                ReportHistoryAction.MEMBER_REMOVED,
                captor.getAllValues().get(0).getAction()
        );

        assertEquals(
                ReportHistoryAction.RESOLVED,
                captor.getAllValues().get(1).getAction()
        );
    }

    @Test
    void blocksUnassigned() {
        canModerate();
        locked(newReport(ReportRoute.GROUP));

        assertStatus(
                HttpStatus.CONFLICT,
                () -> service.resolve(
                        90L,
                        new ResolveReportRequest(
                                ReportResolutionAction.NONE,
                                "Risolta"
                        )
                )
        );
    }

    @Test
    void rejectsReport() {
        Report report = newReport(ReportRoute.GROUP);
        report.takeInCharge(moderator);

        canModerate();
        locked(report);

        ReportResponse result = service.reject(
                90L,
                new ReportNoteRequest("Infondata")
        );

        assertEquals(ReportStatus.REJECTED, result.status());
        assertNotNull(result.closedAt());
    }

    // AMMINISTRAZIONE

    @Test
    void recoversOrphan() {
        Report report = newReport(ReportRoute.GROUP);

        // Il riferimento al gruppo scompare,
        // ma rimane l'identificativo nello snapshot.
        ReflectionTestUtils.setField(report, "group", null);

        current(admin);
        locked(report);

        ReportResponse result = service.takeInCharge(90L);

        assertEquals(ReportRoute.ADMIN, result.route());
        assertEquals(ReportStatus.IN_PROGRESS, result.status());
        assertEquals(5L, result.assignedToUserId());
    }

    @Test
    void blocksAdminRemoval() {
        Report report = newReport(ReportRoute.ADMIN);
        report.takeInCharge(admin);

        current(admin);
        locked(report);

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> service.resolve(
                        90L,
                        new ResolveReportRequest(
                                ReportResolutionAction.REMOVE_MEMBER,
                                "Espulsione"
                        )
                )
        );

        verifyNoInteractions(studyGroupService);
    }


    @Test
    void bansUser() {
        Report report = newReport(ReportRoute.ADMIN);
        report.takeInCharge(admin);

        current(admin);
        locked(report);

        ReportResponse result = service.resolve(
                90L,
                new ResolveReportRequest(
                        ReportResolutionAction.BAN_USER,
                        "Violazioni gravi"
                )
        );

        assertEquals(ReportStatus.RESOLVED, result.status());

        verify(adminService).updateUserStatus(
                2L,
                AccountStatus.BANNED
        );

        ArgumentCaptor<ReportHistory> captor =
                ArgumentCaptor.forClass(ReportHistory.class);

        verify(historyRepository, times(2))
                .save(captor.capture());

        assertEquals(
                ReportHistoryAction.USER_BANNED,
                captor.getAllValues().get(0).getAction()
        );

        assertEquals(
                ReportHistoryAction.RESOLVED,
                captor.getAllValues().get(1).getAction()
        );
    }

    @Test
    void blocksGroupBan() {
        Report report = newReport(ReportRoute.GROUP);
        report.takeInCharge(moderator);

        canModerate();
        locked(report);

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> service.resolve(
                        90L,
                        new ResolveReportRequest(
                                ReportResolutionAction.BAN_USER,
                                "Ban non autorizzato"
                        )
                )
        );

        assertEquals(ReportStatus.IN_PROGRESS, report.getStatus());
        verifyNoInteractions(adminService);
    }

    @Test
    void blocksGeneralBan() {
        Report report = new Report(
                reporter,
                null,
                ReportTargetType.OTHER,
                null,
                null,
                "Problema generale",
                "Segnalazione generale",
                ReportRoute.ADMIN,
                ReportPriority.NORMAL
        );

        ReflectionTestUtils.setField(report, "id", 90L);
        report.takeInCharge(admin);

        current(admin);
        locked(report);

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> service.resolve(
                        90L,
                        new ResolveReportRequest(
                                ReportResolutionAction.BAN_USER,
                                "Ban non consentito"
                        )
                )
        );

        verifyNoInteractions(adminService);
    }

    @Test
    void blocksBannedUser() {
        target.ban();

        Report report = newReport(ReportRoute.ADMIN);
        report.takeInCharge(admin);

        current(admin);
        locked(report);

        assertStatus(
                HttpStatus.CONFLICT,
                () -> service.resolve(
                        90L,
                        new ResolveReportRequest(
                                ReportResolutionAction.BAN_USER,
                                "Ban ripetuto"
                        )
                )
        );

        assertEquals(ReportStatus.IN_PROGRESS, report.getStatus());
        verifyNoInteractions(adminService);
    }

    @Test
    void adminReadsEscalatedReport() {
        User owner = user(4L);

        Report report = newReport(ReportRoute.OWNER);
        report.takeInCharge(owner);

        locked(report);
        member(owner, GroupRole.OWNER);

        // Prima agisce il proprietario, poi l'amministratore.
        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(owner.getId(), admin.getId(), admin.getId());

        when(userRepository.findById(owner.getId()))
                .thenReturn(Optional.of(owner));

        when(userRepository.findById(admin.getId()))
                .thenReturn(Optional.of(admin));

        when(reportRepository.findById(90L))
                .thenReturn(Optional.of(report));

        // Il proprietario inoltra la segnalazione.
        service.escalate(
                90L,
                new ReportNoteRequest("Richiede intervento amministrativo")
        );

        assertEquals(ReportRoute.ADMIN, report.getRoute());
        assertEquals(ReportStatus.ESCALATED, report.getStatus());

        // L'amministratore deve poter aprire il dettaglio.
        ReportResponse result = service.getReport(90L);

        assertEquals(ReportRoute.ADMIN, result.route());
        assertEquals(ReportStatus.ESCALATED, result.status());

        // Deve poter consultare anche lo storico.
        assertDoesNotThrow(() -> service.getHistory(90L));
    }

}