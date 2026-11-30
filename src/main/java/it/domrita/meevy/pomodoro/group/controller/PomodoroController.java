package it.domrita.meevy.pomodoro.group.controller;
import it.domrita.meevy.pomodoro.group.dto.GroupPomodoroResponse;
import it.domrita.meevy.pomodoro.group.service.GroupPomodoroService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/groups/{groupId}/calendar/events/{eventId}/pomodoro")
@RequiredArgsConstructor
public class PomodoroController {

    private final GroupPomodoroService pomodoroService;

    //Recupera lo stato attuale del Pomodoro condivisoa
    @GetMapping
    public ResponseEntity<GroupPomodoroResponse> getState(
            @PathVariable Long groupId,
            @PathVariable Long eventId
    ) {
        return ResponseEntity.ok(
                pomodoroService.getState(groupId, eventId)
        );
    }

    //Avvia una sessione programmata
    @PostMapping("/start")
    public ResponseEntity<GroupPomodoroResponse> start(
            @PathVariable Long groupId,
            @PathVariable Long eventId
    ) {
        return ResponseEntity.ok(
                pomodoroService.start(groupId, eventId)
        );
    }

    //Sospende il timer
    @PostMapping("/pause")
    public ResponseEntity<GroupPomodoroResponse> pause(
            @PathVariable Long groupId,
            @PathVariable Long eventId
    ) {
        return ResponseEntity.ok(
                pomodoroService.pause(groupId, eventId)
        );
    }

    //Riprende il timer dopo una pausa
    @PostMapping("/resume")
    public ResponseEntity<GroupPomodoroResponse> resume(
            @PathVariable Long groupId,
            @PathVariable Long eventId
    ) {
        return ResponseEntity.ok(
                pomodoroService.resume(groupId, eventId)
        );
    }

    //Annulla la sessione
    @PostMapping("/cancel")
    public ResponseEntity<GroupPomodoroResponse> cancel(
            @PathVariable Long groupId,
            @PathVariable Long eventId
    ) {
        return ResponseEntity.ok(
                pomodoroService.cancel(groupId, eventId)
        );
    }
}