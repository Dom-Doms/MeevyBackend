package it.domrita.meevy.calendar.controller;

import it.domrita.meevy.calendar.dto.CalendarResponse;
import it.domrita.meevy.calendar.service.CalendarViewService;

import lombok.RequiredArgsConstructor;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/groups/{groupId}/calendar")
@RequiredArgsConstructor
public class CalendarViewController {

    private final CalendarViewService calendarViewService;


    // Recupera eventi e attività del calendario del gruppo.
    @GetMapping
    public ResponseEntity<CalendarResponse> getCalendar(
            @PathVariable Long groupId,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to,

            @RequestParam String zone
    ) {

        return ResponseEntity.ok(
                calendarViewService.get(groupId, from, to, zone)
        );
    }
}