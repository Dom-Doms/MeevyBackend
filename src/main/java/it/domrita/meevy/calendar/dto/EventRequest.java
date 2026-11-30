
package it.domrita.meevy.calendar.dto;
import it.domrita.meevy.calendar.role.EventType;
import it.domrita.meevy.calendar.role.StartMode;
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

        Instant scheduledStartAt,

        Instant scheduledEndAt,

        @Positive
        Integer participantLimit,

        @Positive
        Integer studyDurationSeconds,

        @Positive
        Integer breakDurationSeconds,

        @Positive
        Integer cycleCount,

        StartMode startMode

) {
        public EventRequest(
                EventType type,
                String title,
                String description,
                String location,
                Instant scheduledStartAt,
                Instant scheduledEndAt,
                Integer participantLimit
        ) {
                this(
                        type,
                        title,
                        description,
                        location,
                        scheduledStartAt,
                        scheduledEndAt,
                        participantLimit,
                        null,
                        null,
                        null,
                        null
                );
        }
}
