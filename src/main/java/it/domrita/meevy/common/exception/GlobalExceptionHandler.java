
package it.domrita.meevy.common.exception;

import it.domrita.meevy.user.exception.EmailAlreadyRegisteredException;
import it.domrita.meevy.pomodoro.personal.exception.PersonalPomodoroNotFoundException;
import it.domrita.meevy.pomodoro.personal.exception.PersonalPomodoroAlreadyActiveException;
import it.domrita.meevy.pomodoro.personal.exception.PersonalPomodoroInvalidStateException;
import it.domrita.meevy.checklist.exception.ChecklistItemNotFoundException;
import it.domrita.meevy.chat.exception.InvalidGroupMessageException;
import it.domrita.meevy.calendar.exception.EventNotFoundException;

import it.domrita.meevy.auth.exception.InvalidRefreshTokenException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import it.domrita.meevy.checklist.exception.ChecklistNotFoundException;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import it.domrita.meevy.subject.exception.SubjectNotFoundException;
import it.domrita.meevy.group.exception.*;

import it.domrita.meevy.resource.exception.InvalidResourceException;
import it.domrita.meevy.resource.exception.ResourceNotFoundException;
import it.domrita.meevy.resource.exception.ResourceStorageException;

import org.springframework.web.multipart.MaxUploadSizeExceededException;


import java.util.LinkedHashMap;
import java.util.Map;
import it.domrita.meevy.plan.exception.PlanNotFoundException;
import it.domrita.meevy.plan.exception.PlanItemNotFoundException;
import org.springframework.dao.OptimisticLockingFailureException;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler {

    /*
     * Gestisce il tentativo di registrazione
     * con un'email già utilizzata.
     */
    @ExceptionHandler(EmailAlreadyRegisteredException.class)
    public ProblemDetail handleDuplicateEmail(
            EmailAlreadyRegisteredException ex
    ) {
        return createProblem(
                HttpStatus.CONFLICT,
                "EMAIL_ALREADY_REGISTERED",
                ex.getMessage()
        );
    }

    /*
     * Gestisce gli errori di validazione dei DTO.
     * Ad esempio: email non valida o password troppo corta.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(
            MethodArgumentNotValidException ex
    ) {
        Map<String, String> fields = new LinkedHashMap<>();

        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fields.putIfAbsent(
                    error.getField(),
                    error.getDefaultMessage()
            );
        }

        ProblemDetail problem = createProblem(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR",
                "Uno o più campi non sono validi."
        );

        problem.setProperty("fields", fields);

        return problem;
    }

    /*
     * Gestisce un JSON non leggibile o malformato.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleInvalidJson() {
        return createProblem(
                HttpStatus.BAD_REQUEST,
                "INVALID_JSON",
                "Il corpo della richiesta non è valido."
        );
    }
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<Map<String, String>> handleBadCredentials(
            BadCredentialsException ex
    ) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of(
                        "code", "INVALID_CREDENTIALS",
                        "message", "Email o password non valide."
                ));
    }

    /*
     * Gestisce violazioni dei vincoli del database,
     * compresi eventuali conflitti di unicità.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataConflict() {
        return createProblem(
                HttpStatus.CONFLICT,
                "DATA_CONFLICT",
                "I dati inseriti violano un vincolo del database."
        );
    }

    /*
     * Gestisce i tentativi di rinnovo con
     * refresh token non validi o scaduti.
     */
    @ExceptionHandler(InvalidRefreshTokenException.class)
    public ResponseEntity<Map<String, String>> handleInvalidRefreshToken(
            InvalidRefreshTokenException ex
    ) {
        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(Map.of(
                        "code", "INVALID_REFRESH_TOKEN",
                        "message", ex.getMessage()
                ));
    }

    //Gestisce la richiesta di na materia inesistente o non appartenente all'utente
    @ExceptionHandler(SubjectNotFoundException.class)
    public ProblemDetail handleSubjectNotFound(
            SubjectNotFoundException ex
    ){
        return createProblem(
                HttpStatus.NOT_FOUND,
                "SUBJECT_NOT_FOUND",
                ex.getMessage()
        );
    }

    /*
     * Costruisce una risposta di errore uniforme.
     */
    private ProblemDetail createProblem(
            HttpStatus status,
            String code,
            String detail
    ) {
        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(status, detail);

        problem.setTitle(status.getReasonPhrase());
        problem.setProperty("code", code);

        return problem;
    }
    /*
     * POMODORO
     */

    /*
     * La sessione non esiste o non appartiene all'utente.
     */
    @ExceptionHandler(PersonalPomodoroNotFoundException.class)
    public ProblemDetail handlePomodoroNotFound(
            PersonalPomodoroNotFoundException ex
    ) {
        return createProblem(
                HttpStatus.NOT_FOUND,
                "POMODORO_NOT_FOUND",
                ex.getMessage()
        );
    }

    /*
     * Esiste già una sessione personale non terminata.
     */
    @ExceptionHandler(PersonalPomodoroAlreadyActiveException.class)
    public ProblemDetail handlePomodoroAlreadyActive(
            PersonalPomodoroAlreadyActiveException ex
    ) {
        return createProblem(
                HttpStatus.CONFLICT,
                "POMODORO_ALREADY_ACTIVE",
                ex.getMessage()
        );
    }

    /*
     * Operazione non consentita nello stato corrente.
     */
    @ExceptionHandler(PersonalPomodoroInvalidStateException.class)
    public ProblemDetail handlePomodoroInvalidState(
            PersonalPomodoroInvalidStateException ex
    ) {
        return createProblem(
                HttpStatus.CONFLICT,
                "POMODORO_INVALID_STATE",
                ex.getMessage()
        );
    }

    /*
     * RESOURCES
     */

    // Il file non esiste oppure non appartiene all'utente
    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleResourceNotFound(
            ResourceNotFoundException ex
    ) {
        return createProblem(
                HttpStatus.NOT_FOUND,
                "RESOURCE_NOT_FOUND",
                ex.getMessage()
        );
    }

    // File vuoto, nome non valido o altri errori nei dati ricevuti
    @ExceptionHandler(InvalidResourceException.class)
    public ProblemDetail handleInvalidResource(
            InvalidResourceException ex
    ) {
        return createProblem(
                HttpStatus.BAD_REQUEST,
                "INVALID_RESOURCE",
                ex.getMessage()
        );
    }

    // Il documento supera il limite configurato per l'upload
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail handleMaxUploadSize() {
        return createProblem(
                HttpStatus.PAYLOAD_TOO_LARGE,
                "FILE_TOO_LARGE",
                "Il file supera la dimensione massima consentita."
        );
    }

    // Problemi nella lettura o scrittura sul disco
    @ExceptionHandler(ResourceStorageException.class)
    public ProblemDetail handleResourceStorageError(
            ResourceStorageException ex
    ) {
        return createProblem(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "RESOURCE_STORAGE_ERROR",
                ex.getMessage()
        );
    }


// GROUPS

    @ExceptionHandler(GroupNotFoundException.class)
    public ProblemDetail handleGroupNotFound(
            GroupNotFoundException ex
    ) {
        return createProblem(
                HttpStatus.NOT_FOUND,
                "GROUP_NOT_FOUND",
                ex.getMessage()
        );
    }

    @ExceptionHandler(GroupMemberNotFoundException.class)
    public ProblemDetail handleGroupMemberNotFound(
            GroupMemberNotFoundException ex
    ) {
        return createProblem(
                HttpStatus.NOT_FOUND,
                "GROUP_MEMBER_NOT_FOUND",
                ex.getMessage()
        );
    }

    @ExceptionHandler(GroupAccessDeniedException.class)
    public ProblemDetail handleGroupAccessDenied(
            GroupAccessDeniedException ex
    ) {
        return createProblem(
                HttpStatus.FORBIDDEN,
                "GROUP_ACCESS_DENIED",
                ex.getMessage()
        );
    }

    @ExceptionHandler(InvalidGroupRoleException.class)
    public ProblemDetail handleInvalidGroupRole(
            InvalidGroupRoleException ex
    ) {
        return createProblem(
                HttpStatus.BAD_REQUEST,
                "INVALID_GROUP_ROLE",
                ex.getMessage()
        );
    }

    @ExceptionHandler(OwnerCannotLeaveException.class)
    public ProblemDetail handleOwnerCannotLeave(
            OwnerCannotLeaveException ex
    ) {
        return createProblem(
                HttpStatus.CONFLICT,
                "OWNER_CANNOT_LEAVE",
                ex.getMessage()
        );
    }

    @ExceptionHandler(InvalidOwnershipTransferException.class)
    public ProblemDetail handleInvalidOwnershipTransfer(
            InvalidOwnershipTransferException ex
    ) {
        return createProblem(
                HttpStatus.CONFLICT,
                "INVALID_OWNERSHIP_TRANSFER",
                ex.getMessage()
        );
    }


//GROUP INVITATIONS

    @ExceptionHandler(InvalidGroupInvitationException.class)
    public ProblemDetail handleInvalidGroupInvitation(
            InvalidGroupInvitationException ex
    ) {
        return createProblem(
                HttpStatus.NOT_FOUND,
                "INVALID_GROUP_INVITATION",
                ex.getMessage()
        );
    }


    @ExceptionHandler(GroupInvitationExpiredException.class)
    public ProblemDetail handleGroupInvitationExpired(
            GroupInvitationExpiredException ex
    ) {
        return createProblem(
                HttpStatus.GONE,
                "GROUP_INVITATION_EXPIRED",
                ex.getMessage()
        );
    }


    @ExceptionHandler(GroupInvitationUsedException.class)
    public ProblemDetail handleGroupInvitationUsed(
            GroupInvitationUsedException ex
    ) {
        return createProblem(
                HttpStatus.CONFLICT,
                "GROUP_INVITATION_USED",
                ex.getMessage()
        );
    }


    @ExceptionHandler(AlreadyGroupMemberException.class)
    public ProblemDetail handleAlreadyGroupMember(
            AlreadyGroupMemberException ex
    ) {
        return createProblem(
                HttpStatus.CONFLICT,
                "ALREADY_GROUP_MEMBER",
                ex.getMessage()
        );
    }

// CHECKLIST

    @ExceptionHandler(ChecklistNotFoundException.class)
    public ProblemDetail handleChecklistNotFound(
            ChecklistNotFoundException ex
    ) {
        return createProblem(
                HttpStatus.NOT_FOUND,
                "CHECKLIST_NOT_FOUND",
                ex.getMessage()
        );
    }

    @ExceptionHandler(ChecklistItemNotFoundException.class)
    public ProblemDetail handleChecklistItemNotFound(
            ChecklistItemNotFoundException ex
    ) {

        return createProblem(
                HttpStatus.NOT_FOUND,
                "CHECKLIST_ITEM_NOT_FOUND",
                ex.getMessage()
        );
    }



    // Parametri di paginazione della chat non validi.
    @ExceptionHandler(InvalidGroupMessageException.class)
    public ProblemDetail handleInvalidGroupMessage(
            InvalidGroupMessageException ex
    ) {
        return createProblem(
                HttpStatus.BAD_REQUEST,
                "INVALID_GROUP_MESSAGE",
                ex.getMessage()
        );
    }

    /*
     * CALENDAR
     */

    @ExceptionHandler(EventNotFoundException.class)
    public ProblemDetail handleEventNotFound(
            EventNotFoundException ex
    ) {
        return createProblem(
                HttpStatus.NOT_FOUND,
                "EVENT_NOT_FOUND",
                ex.getMessage()
        );
    }

    /*
     * PIANO DI STUDIO CONDIVISO
     */

    // Il gruppo non possiede un piano di studio.
    @ExceptionHandler(PlanNotFoundException.class)
    public ProblemDetail handlePlanNotFound(
            PlanNotFoundException ex
    ) {

        return createProblem(
                HttpStatus.NOT_FOUND,
                "PLAN_NOT_FOUND",
                ex.getMessage()
        );
    }


    // L'attività richiesta non esiste nel piano.
    @ExceptionHandler(PlanItemNotFoundException.class)
    public ProblemDetail handlePlanItemNotFound(
            PlanItemNotFoundException ex
    ) {

        return createProblem(
                HttpStatus.NOT_FOUND,
                "PLAN_ITEM_NOT_FOUND",
                ex.getMessage()
        );
    }


    /*
     * Conflitto tra modifiche concorrenti.
     *
     * Le entità che utilizzano @Version possono generare
     * questa eccezione quando vengono modificate
     * contemporaneamente da transazioni diverse.
     */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLock() {

        return createProblem(
                HttpStatus.CONFLICT,
                "CONCURRENT_MODIFICATION",
                "Il contenuto è stato modificato da un'altra richiesta."
        );
    }
}
