
package it.domrita.meevy.plan.service;

import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.group.exception.GroupAccessDeniedException;
import it.domrita.meevy.group.exception.GroupNotFoundException;
import it.domrita.meevy.group.model.GroupMembership;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.group.repository.GroupMembershipRepository;
import it.domrita.meevy.group.repository.StudyGroupRepository;
import it.domrita.meevy.group.role.GroupRole;
import it.domrita.meevy.plan.dto.*;
import it.domrita.meevy.plan.exception.*;
import it.domrita.meevy.plan.model.GroupPlan;
import it.domrita.meevy.plan.model.PlanItem;
import it.domrita.meevy.plan.repository.PlanItemRepository;
import it.domrita.meevy.plan.repository.PlanRepository;
import it.domrita.meevy.user.model.User;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PlanServiceTest {

    private static final Long GROUP_ID = 10L;
    private static final Long USER_ID = 1L;
    private static final Long PLAN_ID = 20L;
    private static final Long ITEM_ID = 30L;

    @Mock
    private PlanRepository planRepository;

    @Mock
    private PlanItemRepository itemRepository;

    @Mock
    private StudyGroupRepository groupRepository;

    @Mock
    private GroupMembershipRepository membershipRepository;

    @Mock
    private CurrentUserIdProvider currentUserIdProvider;

    @InjectMocks
    private PlanService service;

    private StudyGroup group;
    private User user;
    private User other;
    private GroupPlan plan;
    private PlanItem item;

    @BeforeEach
    void setUp() {
        group = new StudyGroup("Basi di Dati", null);
        ReflectionTestUtils.setField(group, "id", GROUP_ID);

        user = new User(
                "user@example.com", "hash", "Mario", "Rossi"
        );
        ReflectionTestUtils.setField(user, "id", USER_ID);

        other = new User(
                "other@example.com", "hash", "Luca", "Verdi"
        );
        ReflectionTestUtils.setField(other, "id", 2L);

        plan = new GroupPlan(group, user, "Piano SQL");
        ReflectionTestUtils.setField(plan, "id", PLAN_ID);

        item = new PlanItem(
                plan,
                user,
                "Capitolo 1",
                LocalDate.of(2026, 12, 15)
        );
        ReflectionTestUtils.setField(item, "id", ITEM_ID);
    }

    @Test
    void createsPlan() {
        access(GroupRole.MEMBER, true);

        when(planRepository.findByGroup_Id(GROUP_ID))
                .thenReturn(Optional.empty());

        when(planRepository.saveAndFlush(any(GroupPlan.class)))
                .thenAnswer(invocation -> {
                    GroupPlan saved = invocation.getArgument(0);
                    ReflectionTestUtils.setField(saved, "id", PLAN_ID);
                    return saved;
                });

        PlanResponse response = service.create(
                GROUP_ID,
                new PlanRequest("  Preparazione SQL  ")
        );

        assertEquals(PLAN_ID, response.id());
        assertEquals(GROUP_ID, response.groupId());
        assertEquals(USER_ID, response.createdByUserId());
        assertEquals("Preparazione SQL", response.title());

        verify(planRepository).saveAndFlush(any(GroupPlan.class));
    }

    @Test
    void rejectsDuplicatePlan() {
        access(GroupRole.MEMBER, true);
        withPlan();

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.create(
                        GROUP_ID,
                        new PlanRequest("Altro piano")
                )
        );

        assertEquals(409, ex.getStatusCode().value());
        verify(planRepository, never()).save(any());
    }

    @Test
    void rejectsMissingGroup() {
        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(USER_ID);

        when(groupRepository.findByIdForUpdate(GROUP_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                GroupNotFoundException.class,
                () -> service.create(
                        GROUP_ID,
                        new PlanRequest("Piano")
                )
        );

        verifyNoInteractions(planRepository);
    }

    @Test
    void rejectsExternalUser() {
        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(USER_ID);

        when(groupRepository.findByIdForUpdate(GROUP_ID))
                .thenReturn(Optional.of(group));

        when(membershipRepository.findByGroup_IdAndUser_Id(
                GROUP_ID, USER_ID
        )).thenReturn(Optional.empty());

        assertThrows(
                GroupNotFoundException.class,
                () -> service.create(
                        GROUP_ID,
                        new PlanRequest("Piano")
                )
        );

        verifyNoInteractions(planRepository);
    }

    @Test
    void getsPlan() {
        access(GroupRole.MEMBER, false);
        withPlan();

        PlanResponse response = service.get(GROUP_ID);

        assertEquals(PLAN_ID, response.id());
        assertEquals("Piano SQL", response.title());

        verify(groupRepository, never())
                .findByIdForUpdate(anyLong());
    }

    @Test
    void rejectsMissingPlan() {
        access(GroupRole.MEMBER, false);

        when(planRepository.findByGroup_Id(GROUP_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                PlanNotFoundException.class,
                () -> service.get(GROUP_ID)
        );
    }

    @Test
    void creatorUpdatesPlan() {
        access(GroupRole.MEMBER, true);
        withPlan();

        when(planRepository.saveAndFlush(plan))
                .thenReturn(plan);

        PlanResponse response = service.update(
                GROUP_ID,
                new PlanRequest("Nuovo titolo")
        );

        assertEquals("Nuovo titolo", response.title());
    }

    @Test
    void moderatorUpdatesPlan() {
        access(GroupRole.MODERATOR, true);

        GroupPlan otherPlan = new GroupPlan(
                group, other, "Piano iniziale"
        );
        ReflectionTestUtils.setField(otherPlan, "id", PLAN_ID);

        when(planRepository.findByGroup_Id(GROUP_ID))
                .thenReturn(Optional.of(otherPlan));

        when(planRepository.saveAndFlush(otherPlan))
                .thenReturn(otherPlan);

        service.update(
                GROUP_ID,
                new PlanRequest("Piano aggiornato")
        );

        assertEquals("Piano aggiornato", otherPlan.getTitle());
    }

    @Test
    void memberCannotEditPlan() {
        access(GroupRole.MEMBER, true);

        GroupPlan otherPlan = new GroupPlan(
                group, other, "Piano"
        );

        when(planRepository.findByGroup_Id(GROUP_ID))
                .thenReturn(Optional.of(otherPlan));

        assertThrows(
                GroupAccessDeniedException.class,
                () -> service.update(
                        GROUP_ID,
                        new PlanRequest("Nuovo titolo")
                )
        );

        verify(planRepository, never()).saveAndFlush(any());
    }

    @Test
    void ownerDeletesPlan() {
        access(GroupRole.OWNER, true);
        withPlan();

        service.delete(GROUP_ID);

        verify(planRepository).delete(plan);
    }

    @Test
    void memberCannotDeletePlan() {
        access(GroupRole.MEMBER, true);
        withPlan();

        assertThrows(
                GroupAccessDeniedException.class,
                () -> service.delete(GROUP_ID)
        );

        verify(planRepository, never()).delete(any());
    }

    @Test
    void moderatorCannotDeletePlan() {
        access(GroupRole.MODERATOR, true);
        withPlan();

        assertThrows(
                GroupAccessDeniedException.class,
                () -> service.delete(GROUP_ID)
        );

        verify(planRepository, never()).delete(any());
    }

    @Test
    void addsItem() {
        access(GroupRole.MEMBER, true);
        withPlan();

        when(itemRepository.saveAndFlush(any(PlanItem.class)))
                .thenAnswer(invocation -> {
                    PlanItem saved = invocation.getArgument(0);
                    ReflectionTestUtils.setField(saved, "id", ITEM_ID);
                    return saved;
                });

        LocalDate date = LocalDate.of(2026, 12, 20);

        ItemResponse response = service.addItem(
                GROUP_ID,
                new ItemRequest("  Esercizi SQL  ", date)
        );

        assertEquals(ITEM_ID, response.id());
        assertEquals(PLAN_ID, response.planId());
        assertEquals(USER_ID, response.createdByUserId());
        assertEquals("Esercizi SQL", response.text());
        assertEquals(date, response.dueDate());
        assertFalse(response.completed());
    }

    @Test
    void addsItemWithoutDate() {
        access(GroupRole.MEMBER, true);
        withPlan();

        when(itemRepository.saveAndFlush(any(PlanItem.class)))
                .thenAnswer(invocation -> {
                    PlanItem saved = invocation.getArgument(0);
                    ReflectionTestUtils.setField(saved, "id", ITEM_ID);
                    return saved;
                });

        ItemResponse response = service.addItem(
                GROUP_ID,
                new ItemRequest("Capitolo 2", null)
        );

        assertNull(response.dueDate());
        assertFalse(response.completed());
    }

    @Test
    void rejectsInvalidItem() {
        access(GroupRole.MEMBER, true);
        withPlan();

        assertThrows(
                IllegalArgumentException.class,
                () -> service.addItem(
                        GROUP_ID,
                        new ItemRequest(" ", null)
                )
        );

        verify(itemRepository, never()).saveAndFlush(any());
    }

    @Test
    void getsItems() {
        access(GroupRole.MEMBER, false);
        withPlan();

        when(itemRepository.findAllByPlan_IdOrderByIdAsc(PLAN_ID))
                .thenReturn(List.of(item));

        List<ItemResponse> result = service.getItems(GROUP_ID);

        assertEquals(1, result.size());
        assertEquals("Capitolo 1", result.getFirst().text());
    }

    @Test
    void getsEmptyItems() {
        access(GroupRole.MEMBER, false);
        withPlan();

        when(itemRepository.findAllByPlan_IdOrderByIdAsc(PLAN_ID))
                .thenReturn(List.of());

        assertTrue(service.getItems(GROUP_ID).isEmpty());
    }

    @Test
    void creatorUpdatesItem() {
        access(GroupRole.MEMBER, true);
        withPlan();
        withItem();

        when(itemRepository.saveAndFlush(item))
                .thenReturn(item);

        LocalDate date = LocalDate.of(2026, 12, 22);

        ItemResponse response = service.updateItem(
                GROUP_ID,
                ITEM_ID,
                new ItemRequest("Capitolo 2", date)
        );

        assertEquals("Capitolo 2", response.text());
        assertEquals(date, response.dueDate());
    }

    @Test
    void moderatorUpdatesItem() {
        access(GroupRole.MODERATOR, true);
        withPlan();

        PlanItem otherItem = itemByOther();

        when(itemRepository.findByIdAndPlan_Id(ITEM_ID, PLAN_ID))
                .thenReturn(Optional.of(otherItem));

        when(itemRepository.saveAndFlush(otherItem))
                .thenReturn(otherItem);

        service.updateItem(
                GROUP_ID,
                ITEM_ID,
                new ItemRequest("Nuovo testo", null)
        );

        assertEquals("Nuovo testo", otherItem.getText());
        assertNull(otherItem.getDueDate());
    }

    @Test
    void memberCannotEditOtherItem() {
        access(GroupRole.MEMBER, true);
        withPlan();

        when(itemRepository.findByIdAndPlan_Id(ITEM_ID, PLAN_ID))
                .thenReturn(Optional.of(itemByOther()));

        assertThrows(
                GroupAccessDeniedException.class,
                () -> service.updateItem(
                        GROUP_ID,
                        ITEM_ID,
                        new ItemRequest("Modificato", null)
                )
        );

        verify(itemRepository, never()).saveAndFlush(any());
    }

    @Test
    void completesOtherItem() {
        access(GroupRole.MEMBER, true);
        withPlan();

        PlanItem otherItem = itemByOther();

        when(itemRepository.findByIdAndPlan_Id(ITEM_ID, PLAN_ID))
                .thenReturn(Optional.of(otherItem));

        when(itemRepository.saveAndFlush(otherItem))
                .thenReturn(otherItem);

        ItemResponse response = service.completeItem(
                GROUP_ID,
                ITEM_ID,
                new ItemCompletedRequest(true)
        );

        assertTrue(response.completed());
        assertTrue(otherItem.isCompleted());
    }

    @Test
    void reopensItem() {
        access(GroupRole.MEMBER, true);
        withPlan();
        withItem();

        item.setCompleted(true);

        when(itemRepository.saveAndFlush(item))
                .thenReturn(item);

        ItemResponse response = service.completeItem(
                GROUP_ID,
                ITEM_ID,
                new ItemCompletedRequest(false)
        );

        assertFalse(response.completed());
    }

    @Test
    void creatorDeletesItem() {
        access(GroupRole.MEMBER, true);
        withPlan();
        withItem();

        service.deleteItem(GROUP_ID, ITEM_ID);

        verify(itemRepository).delete(item);
    }

    @Test
    void ownerDeletesOtherItem() {
        access(GroupRole.OWNER, true);
        withPlan();

        PlanItem otherItem = itemByOther();

        when(itemRepository.findByIdAndPlan_Id(ITEM_ID, PLAN_ID))
                .thenReturn(Optional.of(otherItem));

        service.deleteItem(GROUP_ID, ITEM_ID);

        verify(itemRepository).delete(otherItem);
    }

    @Test
    void memberCannotDeleteOtherItem() {
        access(GroupRole.MEMBER, true);
        withPlan();

        when(itemRepository.findByIdAndPlan_Id(ITEM_ID, PLAN_ID))
                .thenReturn(Optional.of(itemByOther()));

        assertThrows(
                GroupAccessDeniedException.class,
                () -> service.deleteItem(GROUP_ID, ITEM_ID)
        );

        verify(itemRepository, never()).delete(any());
    }

    @Test
    void rejectsMissingItem() {
        access(GroupRole.MEMBER, true);
        withPlan();

        when(itemRepository.findByIdAndPlan_Id(ITEM_ID, PLAN_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                PlanItemNotFoundException.class,
                () -> service.updateItem(
                        GROUP_ID,
                        ITEM_ID,
                        new ItemRequest("Test", null)
                )
        );
    }

    // Prepara un utente autenticato membro del gruppo.
    private void access(GroupRole role, boolean write) {
        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(USER_ID);

        if (write) {
            when(groupRepository.findByIdForUpdate(GROUP_ID))
                    .thenReturn(Optional.of(group));
        }

        when(membershipRepository.findByGroup_IdAndUser_Id(
                GROUP_ID, USER_ID
        )).thenReturn(Optional.of(
                new GroupMembership(group, user, role)
        ));
    }

    // Rende disponibile il piano del gruppo.
    private void withPlan() {
        when(planRepository.findByGroup_Id(GROUP_ID))
                .thenReturn(Optional.of(plan));
    }

    // Rende disponibile l'attività del piano.
    private void withItem() {
        when(itemRepository.findByIdAndPlan_Id(ITEM_ID, PLAN_ID))
                .thenReturn(Optional.of(item));
    }

    // Crea un'attività appartenente a un altro membro.
    private PlanItem itemByOther() {
        PlanItem result = new PlanItem(
                plan,
                other,
                "Attività di Luca",
                null
        );

        ReflectionTestUtils.setField(result, "id", ITEM_ID);

        return result;
    }
}
