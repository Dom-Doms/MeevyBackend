package it.domrita.meevy.plan.controller;

import it.domrita.meevy.plan.dto.*;
import it.domrita.meevy.plan.service.PlanService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/groups/{groupId}/plan")
@RequiredArgsConstructor
public class PlanController {

    private final PlanService planService;


    // ==================== PIANO DI STUDIO ====================


    // Crea il piano di studio condiviso del gruppo.
    @PostMapping
    public ResponseEntity<PlanResponse> create(
            @PathVariable Long groupId,
            @Valid @RequestBody PlanRequest request
    ) {

        PlanResponse response = planService.create(groupId, request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }


    // Recupera il piano di studio del gruppo.
    @GetMapping
    public ResponseEntity<PlanResponse> get(
            @PathVariable Long groupId
    ) {

        return ResponseEntity.ok(
                planService.get(groupId)
        );
    }


    // Modifica il titolo del piano.
    @PutMapping
    public ResponseEntity<PlanResponse> update(
            @PathVariable Long groupId,
            @Valid @RequestBody PlanRequest request
    ) {

        return ResponseEntity.ok(
                planService.update(groupId, request)
        );
    }


    // Elimina il piano e tutte le sue attività.
    @DeleteMapping
    public ResponseEntity<Void> delete(
            @PathVariable Long groupId
    ) {

        planService.delete(groupId);

        return ResponseEntity.noContent().build();
    }


    // ==================== ATTIVITÀ ====================


    // Aggiunge un'attività alla checklist condivisa.
    @PostMapping("/items")
    public ResponseEntity<ItemResponse> addItem(
            @PathVariable Long groupId,
            @Valid @RequestBody ItemRequest request
    ) {

        ItemResponse response = planService.addItem(groupId, request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }


    // Recupera tutte le attività del piano.
    @GetMapping("/items")
    public ResponseEntity<List<ItemResponse>> getItems(
            @PathVariable Long groupId
    ) {

        return ResponseEntity.ok(
                planService.getItems(groupId)
        );
    }


    // Modifica il testo o la scadenza di un'attività.
    @PutMapping("/items/{itemId}")
    public ResponseEntity<ItemResponse> updateItem(
            @PathVariable Long groupId,
            @PathVariable Long itemId,
            @Valid @RequestBody ItemRequest request
    ) {

        return ResponseEntity.ok(
                planService.updateItem(groupId, itemId, request)
        );
    }


    // Completa oppure riapre un'attività.
    @PatchMapping("/items/{itemId}/completed")
    public ResponseEntity<ItemResponse> completeItem(
            @PathVariable Long groupId,
            @PathVariable Long itemId,
            @Valid @RequestBody ItemCompletedRequest request
    ) {

        return ResponseEntity.ok(
                planService.completeItem(groupId, itemId, request)
        );
    }


    // Elimina un'attività dal piano.
    @DeleteMapping("/items/{itemId}")
    public ResponseEntity<Void> deleteItem(
            @PathVariable Long groupId,
            @PathVariable Long itemId
    ) {

        planService.deleteItem(groupId, itemId);

        return ResponseEntity.noContent().build();
    }
}