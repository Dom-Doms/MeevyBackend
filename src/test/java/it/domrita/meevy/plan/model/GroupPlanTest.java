
package it.domrita.meevy.plan.model;

import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.user.model.User;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class GroupPlanTest {

    private final StudyGroup group =
            new StudyGroup("Basi di Dati", "Preparazione esame");

    private final User user =
            new User("test@example.com", "hash", "Mario", "Rossi");

    @Test
    void createsPlan() {
        GroupPlan plan = new GroupPlan(group, user, "  Esame SQL  ");

        assertSame(group, plan.getGroup());
        assertSame(user, plan.getCreator());
        assertEquals("Esame SQL", plan.getTitle());
    }

    @Test
    void rejectsBlankTitle() {
        assertThrows(IllegalArgumentException.class,
                () -> new GroupPlan(group, user, " "));
    }

    @Test
    void rejectsNullTitle() {
        assertThrows(IllegalArgumentException.class,
                () -> new GroupPlan(group, user, null));
    }

    @Test
    void rejectsLongTitle() {
        assertThrows(IllegalArgumentException.class,
                () -> new GroupPlan(group, user, "a".repeat(151)));
    }

    @Test
    void acceptsMaxTitle() {
        GroupPlan plan = new GroupPlan(
                group, user, "a".repeat(150)
        );

        assertEquals(150, plan.getTitle().length());
    }

    @Test
    void rejectsNullGroup() {
        assertThrows(NullPointerException.class,
                () -> new GroupPlan(null, user, "Piano"));
    }

    @Test
    void rejectsNullCreator() {
        assertThrows(NullPointerException.class,
                () -> new GroupPlan(group, null, "Piano"));
    }

    @Test
    void updatesTitle() {
        GroupPlan plan = new GroupPlan(group, user, "Vecchio");

        plan.updateTitle("  Nuovo piano  ");

        assertEquals("Nuovo piano", plan.getTitle());
    }

    @Test
    void rejectsInvalidUpdate() {
        GroupPlan plan = new GroupPlan(group, user, "Piano");

        assertThrows(IllegalArgumentException.class,
                () -> plan.updateTitle(""));

        assertThrows(IllegalArgumentException.class,
                () -> plan.updateTitle("a".repeat(151)));

        assertEquals("Piano", plan.getTitle());
    }

    @Test
    void setsCreatedAt() {
        GroupPlan plan = new GroupPlan(group, user, "Piano");

        // Simula la callback JPA.
        ReflectionTestUtils.invokeMethod(plan, "onCreate");

        assertNotNull(plan.getCreatedAt());
        assertEquals(plan.getCreatedAt(), plan.getUpdatedAt());
    }

    @Test
    void updatesTimestamp() {
        GroupPlan plan = new GroupPlan(group, user, "Piano");

        ReflectionTestUtils.setField(
                plan, "updatedAt", Instant.EPOCH
        );

        ReflectionTestUtils.invokeMethod(plan, "onUpdate");

        assertTrue(plan.getUpdatedAt().isAfter(Instant.EPOCH));
    }
}
