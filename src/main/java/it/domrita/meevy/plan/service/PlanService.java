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
import it.domrita.meevy.plan.exception.PlanItemNotFoundException;
import it.domrita.meevy.plan.exception.PlanNotFoundException;
import it.domrita.meevy.plan.model.GroupPlan;
import it.domrita.meevy.plan.model.PlanItem;
import it.domrita.meevy.plan.repository.PlanItemRepository;
import it.domrita.meevy.plan.repository.PlanRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class PlanService {

    private final PlanRepository planRepository;
    private final PlanItemRepository itemRepository;

    private final StudyGroupRepository studyGroupRepository;
    private final GroupMembershipRepository membershipRepository;

    private final CurrentUserIdProvider currentUserIdProvider;


    // ==================== PIANO DI STUDIO ====================


    // Crea il piano di studio condiviso del gruppo.
    public PlanResponse create(Long groupId, PlanRequest request) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        /*
         * Blocchiamo il gruppo per impedire che due richieste
         * concorrenti creino due piani per lo stesso gruppo.
         *
         * Il vincolo UNIQUE su group_plan.group_id
         * rappresenta un'ulteriore protezione nel database.
         */
        StudyGroup group = lockGroup(groupId);

        GroupMembership membership = requireMembership(groupId, userId);

        if (planRepository.findByGroup_Id(groupId).isPresent()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Il gruppo ha già un piano di studio."
            );
        }

        GroupPlan plan = new GroupPlan(
                group,
                membership.getUser(),
                request.title()
        );

        GroupPlan saved = planRepository.saveAndFlush(plan);

        return PlanResponse.from(saved);
    }


    // Recupera il piano di studio del gruppo.
    @Transactional(readOnly = true)
    public PlanResponse get(Long groupId) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        requireMembership(groupId, userId);

        GroupPlan plan = requirePlan(groupId);

        return PlanResponse.from(plan);
    }


    // Modifica il titolo del piano di studio.
    public PlanResponse update(Long groupId, PlanRequest request) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        lockGroup(groupId);

        GroupMembership membership = requireMembership(groupId, userId);

        GroupPlan plan = requirePlan(groupId);

        requireEditor(membership, plan.getCreator().getId());

        plan.updateTitle(request.title());

        GroupPlan saved = planRepository.saveAndFlush(plan);

        return PlanResponse.from(saved);
    }


    // Elimina il piano e tutte le attività che contiene.
    public void delete(Long groupId) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        lockGroup(groupId);

        GroupMembership membership = requireMembership(groupId, userId);

        GroupPlan plan = requirePlan(groupId);

        // L'eliminazione dell'intero piano è riservata al proprietario del gruppo.

        requireOwner(membership);

        //La foreign key con ON DELETE CASCADE elimina anche le attività associate.

        planRepository.delete(plan);
    }


    // ==================== ATTIVITÀ ====================


    // Aggiunge un'attività alla checklist condivisa.
    public ItemResponse addItem(Long groupId, ItemRequest request) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        lockGroup(groupId);

        GroupMembership membership = requireMembership(groupId, userId);

        GroupPlan plan = requirePlan(groupId);

        PlanItem item = new PlanItem(
                plan,
                membership.getUser(),
                request.text(),
                request.dueDate()
        );

        PlanItem saved = itemRepository.saveAndFlush(item);

        return ItemResponse.from(saved);
    }


    // Recupera tutte le attività del piano.
    @Transactional(readOnly = true)
    public List<ItemResponse> getItems(Long groupId) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        requireMembership(groupId, userId);

        GroupPlan plan = requirePlan(groupId);

        return itemRepository
                .findAllByPlan_IdOrderByIdAsc(plan.getId())
                .stream()
                .map(ItemResponse::from)
                .toList();
    }


    // Modifica il testo o la scadenza di un'attività.
    public ItemResponse updateItem(
            Long groupId,
            Long itemId,
            ItemRequest request
    ) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        lockGroup(groupId);

        GroupMembership membership = requireMembership(groupId, userId);

        GroupPlan plan = requirePlan(groupId);

        PlanItem item = requireItem(plan, itemId);

        requireEditor(membership, item.getCreator().getId());

        item.updateDetails(
                request.text(),
                request.dueDate()
        );

        PlanItem saved = itemRepository.saveAndFlush(item);

        return ItemResponse.from(saved);
    }


    // Completa o riapre un'attività della checklist.
    public ItemResponse completeItem(
            Long groupId,
            Long itemId,
            ItemCompletedRequest request
    ) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        lockGroup(groupId);

        /*
         * Qualsiasi membro del gruppo può modificare
         * lo stato di completamento di un'attività.
         */
        requireMembership(groupId, userId);

        GroupPlan plan = requirePlan(groupId);

        PlanItem item = requireItem(plan, itemId);

        /*
         * Lo stato è memorizzato sull'attività,
         * quindi è condiviso da tutti i membri.
         */
        item.setCompleted(request.completed());

        PlanItem saved = itemRepository.saveAndFlush(item);

        return ItemResponse.from(saved);
    }


    // Elimina un'attività dal piano di studio.
    public void deleteItem(Long groupId, Long itemId) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        lockGroup(groupId);

        GroupMembership membership = requireMembership(groupId, userId);

        GroupPlan plan = requirePlan(groupId);

        PlanItem item = requireItem(plan, itemId);

        requireEditor(membership, item.getCreator().getId());

        itemRepository.delete(item);
    }


    // ==================== METODI PRIVATI ====================


    // Blocca il gruppo durante le operazioni di modifica.
    private StudyGroup lockGroup(Long groupId) {

        return studyGroupRepository.findByIdForUpdate(groupId)
                .orElseThrow(() -> new GroupNotFoundException(groupId));
    }


    // Verifica che l'utente appartenga al gruppo.
    private GroupMembership requireMembership(
            Long groupId,
            Long userId
    ) {

        return membershipRepository
                .findByGroup_IdAndUser_Id(groupId, userId)
                .orElseThrow(() -> new GroupNotFoundException(groupId));
    }


    // Recupera il piano associato al gruppo.
    private GroupPlan requirePlan(Long groupId) {

        return planRepository.findByGroup_Id(groupId)
                .orElseThrow(() -> new PlanNotFoundException(groupId));
    }


    // Recupera un'attività appartenente al piano indicato.
    private PlanItem requireItem(GroupPlan plan, Long itemId) {

        return itemRepository
                .findByIdAndPlan_Id(itemId, plan.getId())
                .orElseThrow(() -> new PlanItemNotFoundException(itemId));
    }


    /*
     * Il creatore può modificare ciò che ha creato.
     * OWNER e MODERATOR possono intervenire
     * indipendentemente da chi sia il creatore.
     */
    private void requireEditor(
            GroupMembership membership,
            Long creatorId
    ) {

        GroupRole role = membership.getRole();

        if (role == GroupRole.OWNER || role == GroupRole.MODERATOR) {
            return;
        }

        if (membership.getUser().getId().equals(creatorId)) {
            return;
        }

        throw new GroupAccessDeniedException(
                "Non hai i permessi per modificare questo contenuto."
        );
    }


    // Verifica che l'utente sia il proprietario del gruppo.
    private void requireOwner(GroupMembership membership) {

        if (membership.getRole() != GroupRole.OWNER) {
            throw new GroupAccessDeniedException(
                    "Solo il proprietario può eliminare il piano di studio."
            );
        }
    }
}