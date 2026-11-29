package it.domrita.meevy.calendar.dto;

import it.domrita.meevy.calendar.model.GroupEventParticipant;
import it.domrita.meevy.user.model.User;

import java.time.Instant;

public record ParticipantResponse(
        Long eventId,
        Long userId,
        String firstName,
        String lastName,
        Instant joinedAt
) {

    public static ParticipantResponse from(GroupEventParticipant participant) {

        User user = participant.getUser();

        return new ParticipantResponse(
                participant.getEvent().getId(),
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                participant.getJoinedAt()
        );
    }
}