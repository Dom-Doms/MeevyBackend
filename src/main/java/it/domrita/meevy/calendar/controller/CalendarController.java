package it.domrita.meevy.calendar.controller;

import java.time.Instant;
import java.util.List;

import it.domrita.meevy.calendar.dto.EventRequest;
import it.domrita.meevy.calendar.dto.EventResponse;
import it.domrita.meevy.calendar.service.CalendarService;
import it.domrita.meevy.calendar.dto.EventUpdateRequest;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/groups/{groupId}/calendar/events")
@RequiredArgsConstructor
public class CalendarController {

    private final CalendarService calendarService;

    // Crea un evento nel calendario del gruppo.
      // Il Service verifica l'appartenenza al gruppo e seleziona la Strategy in base al tipo richiesto.

    @PostMapping
    public ResponseEntity<EventResponse> createEvent(
            @PathVariable Long groupId,
            @Valid @RequestBody EventRequest request
    ) {
        EventResponse response = EventResponse.from(
                calendarService.create(groupId, request)
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }


    //Recupera gli eventi del gruppo nell'intervallo richiesto.
     //L'estremo iniziale è incluso, quello finale è escluso.

    @GetMapping
    public ResponseEntity<List<EventResponse>> getEvents(
            @PathVariable Long groupId,
            @RequestParam("from") Instant from,
            @RequestParam("to") Instant to
    ) {
        return ResponseEntity.ok(
                calendarService.getEvents(groupId, from, to)
        );
    }

    //Recupera il dettaglio di un singolo evento.

    @GetMapping("/{eventId}")
    public ResponseEntity<EventResponse> getEvent(
            @PathVariable Long groupId,
            @PathVariable Long eventId
    ) {
        return ResponseEntity.ok(
                calendarService.getEvent(groupId, eventId)
        );
    }

    //Modifica i dettagli di un evento.Il tipo non può essere modificato.

    @PutMapping("/{eventId}")
    public ResponseEntity<EventResponse> updateEvent(
            @PathVariable Long groupId,
            @PathVariable Long eventId,
            @Valid @RequestBody EventUpdateRequest request
    ) {
        return ResponseEntity.ok(
                calendarService.updateEvent(groupId, eventId, request)
        );
    }

    //Elimina logicamente un evento.

    @DeleteMapping("/{eventId}")
    public ResponseEntity<Void> deleteEvent(
            @PathVariable Long groupId,
            @PathVariable Long eventId
    ) {
        calendarService.deleteEvent(groupId, eventId);

        return ResponseEntity.noContent().build();
    }

}