
package it.domrita.meevy.calendar.dto;

import it.domrita.meevy.calendar.role.EventType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record EventRequest(

        @NotNull
        EventType type,

        @NotBlank
        @Size(max = 150)
        String title,

        @Size(max = 1000)
        String description,

        @Size(max = 255)
        String location,

        @NotNull
        Instant scheduledStartAt,

        @NotNull
        Instant scheduledEndAt,

        @Positive
        Integer participantLimit

) {
}
