package it.domrita.meevy.calendar.controller;

import it.domrita.meevy.calendar.dto.ParticipantResponse;
import it.domrita.meevy.calendar.service.ParticipantService;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/groups/{groupId}/calendar/events/{eventId}/participants")
@RequiredArgsConstructor
public class ParticipantController {

    private final ParticipantService participantService;

    // Iscrive l'utente corrente alla sessione.
    @PutMapping("/me")
    public ResponseEntity<ParticipantResponse> join(
            @PathVariable Long groupId,
            @PathVariable Long eventId
    ) {
        return ResponseEntity.ok(
                participantService.join(groupId, eventId)
        );
    }

    // L'utente corrente abbandona la sessione.
    @DeleteMapping("/me")
    public ResponseEntity<Void> leave(
            @PathVariable Long groupId,
            @PathVariable Long eventId
    ) {
        participantService.leave(groupId, eventId);

        return ResponseEntity.noContent().build();
    }

    // Recupera gli iscritti alla sessione.
    @GetMapping
    public ResponseEntity<List<ParticipantResponse>> getParticipants(
            @PathVariable Long groupId,
            @PathVariable Long eventId
    ) {
        return ResponseEntity.ok(
                participantService.getParticipants(groupId, eventId)
        );
    }
}