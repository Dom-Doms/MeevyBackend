package it.domrita.meevy.calendar.service;

import it.domrita.meevy.calendar.dto.CalendarResponse;
import it.domrita.meevy.calendar.dto.EventResponse;

import it.domrita.meevy.plan.dto.ItemResponse;
import it.domrita.meevy.plan.repository.PlanItemRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CalendarViewService {

    private final CalendarService calendarService;
    private final PlanItemRepository itemRepository;


    /*
     * Recupera il contenuto del calendario del gruppo:
     *
     * - Eventi e sessioni programmati.
     * - Attività del piano di studio con scadenza.
     *
     * L'inizio dell'intervallo è incluso,
     * mentre la fine è esclusa.
     */
    @Transactional(readOnly = true)
    public CalendarResponse get(
            Long groupId,
            LocalDate from,
            LocalDate to,
            String zone
    ) {

        if (from == null || to == null || !from.isBefore(to)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "L'intervallo di date non è valido."
            );
        }

        /*
         * Il fuso orario viene fornito dal client.
         * Serve a interpretare correttamente gli orari
         * delle sessioni rispetto ai giorni del calendario.
         */
        ZoneId zoneId = parseZone(zone);

        Instant start = from.atStartOfDay(zoneId).toInstant();
        Instant end = to.atStartOfDay(zoneId).toInstant();

        /*
         * Riutilizziamo CalendarService:
         * verifica già che l'utente appartenga al gruppo
         * e recupera soltanto gli eventi visibili.
         */
        List<EventResponse> events = calendarService.getEvents(
                groupId,
                start,
                end
        );

        /*
         * Recuperiamo soltanto le attività con scadenza
         * compresa nell'intervallo richiesto.
         *
         * Non creiamo nuovi GroupCalendarEvent:
         * le attività rimangono PlanItem.
         */
        List<ItemResponse> items = itemRepository
                .findDueInRange(groupId, from, to)
                .stream()
                .map(ItemResponse::from)
                .toList();

        return new CalendarResponse(events, items);
    }


    // Verifica il fuso orario ricevuto dal client.
    private ZoneId parseZone(String zone) {

        if (zone == null || zone.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Il fuso orario è obbligatorio."
            );
        }

        try {
            return ZoneId.of(zone);
        } catch (DateTimeException ex) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Il fuso orario non è valido.",
                    ex
            );
        }
    }
}