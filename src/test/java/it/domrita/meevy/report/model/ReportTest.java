package it.domrita.meevy.report.model;

import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.report.role.*;
import it.domrita.meevy.user.model.User;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

class ReportTest {

    private User user() {
        return new User("test@example.com", "hash", "Mario", "Rossi");
    }

    private Report newReport() {
        StudyGroup group = new StudyGroup("Java", "Studio");
        ReflectionTestUtils.setField(group, "id", 10L);

        return new Report(
                user(), group, ReportTargetType.USER,
                2L, user(), "Utente #2", "Insulti",
                ReportRoute.GROUP, ReportPriority.NORMAL
        );
    }

    @Test
    void startsOpen() {
        Report report = newReport();

        assertEquals(ReportStatus.OPEN, report.getStatus());
        assertNull(report.getAssignedTo());
        assertNull(report.getClosedAt());
    }

    @Test
    void takesAndCloses() {
        Report report = newReport();
        User moderator = user();

        report.takeInCharge(moderator);

        assertEquals(ReportStatus.IN_PROGRESS, report.getStatus());
        assertSame(moderator, report.getAssignedTo());

        report.close(ReportStatus.RESOLVED);

        assertEquals(ReportStatus.RESOLVED, report.getStatus());
        assertNotNull(report.getClosedAt());
    }

    @Test
    void escalates() {
        Report report = newReport();
        report.takeInCharge(user());

        report.escalate();

        assertEquals(ReportStatus.ESCALATED, report.getStatus());
        assertEquals(ReportRoute.ADMIN, report.getRoute());
        assertEquals(ReportPriority.HIGH, report.getPriority());
        assertNull(report.getAssignedTo());
    }

    @Test
    void blocksInvalidClose() {
        Report report = newReport();

        assertThrows(
                IllegalStateException.class,
                () -> report.close(ReportStatus.RESOLVED)
        );
    }

    @Test
    void recoversOrphan() {
        Report report = newReport();
        User admin = user();

        // Simula un gruppo eliminato, conservando lo snapshot.
        ReflectionTestUtils.setField(report, "group", null);

        report.assignOrphanToAdmin(admin);

        assertEquals(ReportStatus.IN_PROGRESS, report.getStatus());
        assertEquals(ReportRoute.ADMIN, report.getRoute());
        assertSame(admin, report.getAssignedTo());
        assertEquals(10L, report.getGroupIdSnapshot());
    }
}