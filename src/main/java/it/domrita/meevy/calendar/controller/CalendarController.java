package it.domrita.meevy.calendar.controller;

import it.domrita.meevy.calendar.dto.EventRequest;
import it.domrita.meevy.calendar.dto.EventResponse;
import it.domrita.meevy.calendar.service.CalendarService;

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
}