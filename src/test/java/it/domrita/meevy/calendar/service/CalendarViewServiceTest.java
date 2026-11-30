
package it.domrita.meevy.calendar.service;

import it.domrita.meevy.calendar.dto.CalendarResponse;
import it.domrita.meevy.calendar.dto.EventResponse;
import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.plan.model.GroupPlan;
import it.domrita.meevy.plan.model.PlanItem;
import it.domrita.meevy.plan.repository.PlanItemRepository;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.user.model.User;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CalendarViewServiceTest {

    private static final Long GROUP_ID = 10L;

    @Mock
    private CalendarService calendarService;

    @Mock
    private PlanItemRepository itemRepository;

    @InjectMocks
    private CalendarViewService service;

    private PlanItem item;

    @BeforeEach
    void setUp() {
        StudyGroup group = new StudyGroup("Basi di Dati", null);
        ReflectionTestUtils.setField(group, "id", GROUP_ID);

        User user = new User(
                "test@example.com", "hash", "Mario", "Rossi"
        );
        ReflectionTestUtils.setField(user, "id", 1L);

        GroupPlan plan = new GroupPlan(group, user, "Piano SQL");
        ReflectionTestUtils.setField(plan, "id", 20L);

        item = new PlanItem(
                plan,
                user,
                "Capitolo 1",
                LocalDate.of(2026, 12, 15)
        );
        ReflectionTestUtils.setField(item, "id", 30L);
    }

    @Test
    void getsCalendar() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2027, 1, 1);

        EventResponse event = new EventResponse(
                40L,
                GROUP_ID,
                1L,
                EventType.IN_PRESENCE_SESSION,
                "Ripasso SQL",
                null,
                "Biblioteca",
                Instant.parse("2026-12-10T14:00:00Z"),
                Instant.parse("2026-12-10T16:00:00Z"),
                5,
                Instant.parse("2026-11-30T12:00:00Z"),
                Instant.parse("2026-11-30T12:00:00Z")
        );

        when(calendarService.getEvents(
                eq(GROUP_ID),
                any(Instant.class),
                any(Instant.class)
        )).thenReturn(List.of(event));

        when(itemRepository.findDueInRange(GROUP_ID, from, to))
                .thenReturn(List.of(item));

        CalendarResponse result = service.get(
                GROUP_ID, from, to, "Europe/Rome"
        );

        assertEquals(1, result.events().size());
        assertEquals(1, result.items().size());

        assertEquals("Ripasso SQL", result.events().getFirst().title());
        assertEquals("Capitolo 1", result.items().getFirst().text());
    }

    @Test
    void getsEmptyCalendar() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2027, 1, 1);

        when(calendarService.getEvents(
                eq(GROUP_ID), any(), any()
        )).thenReturn(List.of());

        when(itemRepository.findDueInRange(GROUP_ID, from, to))
                .thenReturn(List.of());

        CalendarResponse result = service.get(
                GROUP_ID, from, to, "Europe/Rome"
        );

        assertTrue(result.events().isEmpty());
        assertTrue(result.items().isEmpty());
    }

    @Test
    void keepsCompletedItems() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2027, 1, 1);

        item.setCompleted(true);

        when(calendarService.getEvents(
                eq(GROUP_ID), any(), any()
        )).thenReturn(List.of());

        when(itemRepository.findDueInRange(GROUP_ID, from, to))
                .thenReturn(List.of(item));

        CalendarResponse result = service.get(
                GROUP_ID, from, to, "Europe/Rome"
        );

        assertEquals(1, result.items().size());
        assertTrue(result.items().getFirst().completed());
    }

    @Test
    void convertsRomeTime() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 2);

        service.get(GROUP_ID, from, to, "Europe/Rome");

        // A dicembre Roma è un'ora avanti rispetto a UTC.
        verify(calendarService).getEvents(
                GROUP_ID,
                Instant.parse("2026-11-30T23:00:00Z"),
                Instant.parse("2026-12-01T23:00:00Z")
        );

        verify(itemRepository).findDueInRange(
                GROUP_ID, from, to
        );
    }

    @Test
    void handlesDaylightSaving() {
        LocalDate from = LocalDate.of(2026, 3, 29);
        LocalDate to = LocalDate.of(2026, 3, 30);

        service.get(GROUP_ID, from, to, "Europe/Rome");

        // Il 29 marzo cambia l'ora: il giorno dura 23 ore.
        verify(calendarService).getEvents(
                GROUP_ID,
                Instant.parse("2026-03-28T23:00:00Z"),
                Instant.parse("2026-03-29T22:00:00Z")
        );
    }

    @Test
    void rejectsEqualDates() {
        LocalDate date = LocalDate.of(2026, 12, 1);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.get(
                        GROUP_ID, date, date, "Europe/Rome"
                )
        );

        assertEquals(400, ex.getStatusCode().value());
        verifyNoInteractions(calendarService, itemRepository);
    }

    @Test
    void rejectsReversedDates() {
        LocalDate from = LocalDate.of(2026, 12, 10);
        LocalDate to = LocalDate.of(2026, 12, 1);

        assertThrows(
                ResponseStatusException.class,
                () -> service.get(
                        GROUP_ID, from, to, "Europe/Rome"
                )
        );

        verifyNoInteractions(calendarService, itemRepository);
    }

    @Test
    void rejectsNullDates() {
        assertThrows(
                ResponseStatusException.class,
                () -> service.get(
                        GROUP_ID,
                        null,
                        LocalDate.of(2026, 12, 1),
                        "Europe/Rome"
                )
        );

        assertThrows(
                ResponseStatusException.class,
                () -> service.get(
                        GROUP_ID,
                        LocalDate.of(2026, 12, 1),
                        null,
                        "Europe/Rome"
                )
        );

        verifyNoInteractions(calendarService, itemRepository);
    }

    @Test
    void rejectsMissingZone() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 2);

        assertThrows(
                ResponseStatusException.class,
                () -> service.get(GROUP_ID, from, to, null)
        );

        assertThrows(
                ResponseStatusException.class,
                () -> service.get(GROUP_ID, from, to, " ")
        );

        verifyNoInteractions(calendarService, itemRepository);
    }

    @Test
    void rejectsInvalidZone() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 2);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.get(
                        GROUP_ID, from, to, "ZonaNonValida"
                )
        );

        assertEquals(400, ex.getStatusCode().value());
        verifyNoInteractions(calendarService, itemRepository);
    }
}
