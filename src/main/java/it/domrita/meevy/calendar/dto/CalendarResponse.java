package it.domrita.meevy.calendar.dto;

import it.domrita.meevy.plan.dto.ItemResponse;

import java.util.List;

public record CalendarResponse(
        List<EventResponse> events,
        List<ItemResponse> items
) {
}