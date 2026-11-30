
package it.domrita.meevy.plan.model;

import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.user.model.User;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class PlanItemTest {

    private GroupPlan plan;
    private User user;

    @BeforeEach
    void setUp() {
        StudyGroup group = new StudyGroup("Basi di Dati", null);

        user = new User(
                "test@example.com", "hash", "Mario", "Rossi"
        );

        plan = new GroupPlan(group, user, "Preparazione esame");
    }

    @Test
    void createsItem() {
        LocalDate date = LocalDate.of(2026, 12, 15);

        PlanItem item = new PlanItem(
                plan, user, "  Capitolo 1  ", date
        );

        assertEquals("Capitolo 1", item.getText());
        assertEquals(date, item.getDueDate());
        assertFalse(item.isCompleted());
        assertSame(plan, item.getPlan());
        assertSame(user, item.getCreator());
    }

    @Test
    void allowsNoDeadline() {
        PlanItem item = new PlanItem(
                plan, user, "Capitolo 1", null
        );

        assertNull(item.getDueDate());
    }

    @Test
    void rejectsBlankText() {
        assertThrows(IllegalArgumentException.class,
                () -> new PlanItem(plan, user, " ", null));
    }

    @Test
    void rejectsNullText() {
        assertThrows(IllegalArgumentException.class,
                () -> new PlanItem(plan, user, null, null));
    }

    @Test
    void rejectsLongText() {
        assertThrows(IllegalArgumentException.class,
                () -> new PlanItem(
                        plan, user, "a".repeat(1001), null
                ));
    }

    @Test
    void acceptsMaxText() {
        PlanItem item = new PlanItem(
                plan, user, "a".repeat(1000), null
        );

        assertEquals(1000, item.getText().length());
    }

    @Test
    void rejectsNullPlan() {
        assertThrows(NullPointerException.class,
                () -> new PlanItem(null, user, "Capitolo", null));
    }

    @Test
    void rejectsNullCreator() {
        assertThrows(NullPointerException.class,
                () -> new PlanItem(plan, null, "Capitolo", null));
    }

    @Test
    void updatesDetails() {
        PlanItem item = new PlanItem(
                plan, user, "Capitolo 1", null
        );

        LocalDate date = LocalDate.of(2026, 12, 20);

        item.updateDetails("  Capitolo 2  ", date);

        assertEquals("Capitolo 2", item.getText());
        assertEquals(date, item.getDueDate());
    }

    @Test
    void removesDeadline() {
        PlanItem item = new PlanItem(
                plan,
                user,
                "Capitolo 1",
                LocalDate.of(2026, 12, 15)
        );

        item.updateDetails("Capitolo 1", null);

        assertNull(item.getDueDate());
    }

    @Test
    void rejectsInvalidUpdate() {
        PlanItem item = new PlanItem(
                plan, user, "Capitolo 1", null
        );

        assertThrows(IllegalArgumentException.class,
                () -> item.updateDetails("", null));

        assertThrows(IllegalArgumentException.class,
                () -> item.updateDetails("a".repeat(1001), null));

        assertEquals("Capitolo 1", item.getText());
    }

    @Test
    void completesItem() {
        PlanItem item = new PlanItem(
                plan, user, "Capitolo 1", null
        );

        item.setCompleted(true);

        assertTrue(item.isCompleted());
    }

    @Test
    void reopensItem() {
        PlanItem item = new PlanItem(
                plan, user, "Capitolo 1", null
        );

        item.setCompleted(true);
        item.setCompleted(false);

        assertFalse(item.isCompleted());
    }

    @Test
    void setsCreatedAt() {
        PlanItem item = new PlanItem(
                plan, user, "Capitolo 1", null
        );

        ReflectionTestUtils.invokeMethod(item, "onCreate");

        assertNotNull(item.getCreatedAt());
        assertEquals(item.getCreatedAt(), item.getUpdatedAt());
    }

    @Test
    void updatesTimestamp() {
        PlanItem item = new PlanItem(
                plan, user, "Capitolo 1", null
        );

        ReflectionTestUtils.setField(
                item, "updatedAt", Instant.EPOCH
        );

        ReflectionTestUtils.invokeMethod(item, "onUpdate");

        assertTrue(item.getUpdatedAt().isAfter(Instant.EPOCH));
    }
}
