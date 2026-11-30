package it.domrita.meevy.flashcard.service;

import it.domrita.meevy.flashcard.dto.FlashcardUpdateRequest;
import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.flashcard.controller.FlashcardController;
import it.domrita.meevy.flashcard.dto.FlashcardRequest;
import it.domrita.meevy.flashcard.dto.FlashcardResponse;
import it.domrita.meevy.flashcard.model.Flashcard;
import it.domrita.meevy.flashcard.repository.FlashcardRepository;
import it.domrita.meevy.subject.exception.SubjectNotFoundException;
import it.domrita.meevy.subject.model.Subject;
import it.domrita.meevy.subject.repository.SubjectRepository;
import it.domrita.meevy.user.model.User;
import it.domrita.meevy.user.repository.UserRepository;
import it.domrita.meevy.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import it.domrita.meevy.flashcard.exception.FlashcardNotFoundException;
import java.util.List;
import it.domrita.meevy.common.security.OpaqueTokenGenerator;
import it.domrita.meevy.flashcard.model.FlashcardEditLease;
import it.domrita.meevy.flashcard.repository.FlashcardEditLeaseRepository;
import it.domrita.meevy.flashcard.repository.FlashcardShareRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;

@Service
@RequiredArgsConstructor
@Transactional
public class FlashcardService {

    private final FlashcardRepository flashcardRepository;
    private final SubjectRepository subjectRepository;
    private final UserRepository userRepository;
    private final CurrentUserIdProvider currentUserIdProvider;
    private final FlashcardShareRepository shareRepo;
    private final FlashcardEditLeaseRepository leaseRepo;


    public FlashcardResponse createFlashcard(FlashcardRequest request) {

        //recupera l'id dell'utente
        Long userId = currentUserIdProvider.getCurrentUserId();

        User user =userRepository.findById(userId).
                orElseThrow(() -> new IllegalStateException("Utente non trovato"));

        Subject subject = subjectRepository
                .findByIdAndUser_Id(request.subjectId(), userId)
                .orElseThrow(() -> new SubjectNotFoundException(request.subjectId()));

        //crea la flashcard
        Flashcard flashcard = new Flashcard(user, subject, request.question().trim(), request.answer().trim());

        //salva la flashcard nel database
        Flashcard savedFlashcard = flashcardRepository.save(flashcard);

        //restituisce i dati della flashcard creata
        return toResponse(savedFlashcard);


    }

    @Transactional(readOnly = true)
    public List<FlashcardResponse> getAllFlashcards() {

        Long userId = currentUserIdProvider.getCurrentUserId();

        return flashcardRepository.findAllByUser_IdOrderByIdAsc(userId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FlashcardResponse> getFlashcardsBySubjectId(Long subjectId) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        subjectRepository.findByIdAndUser_Id(subjectId, userId)
                .orElseThrow(() -> new SubjectNotFoundException(subjectId));

        return flashcardRepository
                .findAllByUser_IdAndSubject_IdOrderByIdAsc(userId, subjectId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public FlashcardResponse getFlashcardById(Long id) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        Flashcard flashcard = flashcardRepository.findByIdAndUser_Id(id, userId)
                .orElseThrow(() -> new FlashcardNotFoundException(id));

        return toResponse(flashcard);

    }

    public FlashcardResponse updateFlashcard(Long id, FlashcardUpdateRequest request) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        //Blocchiamo la flashcard mentre viene modificata
        Flashcard flashcard = flashcardRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new FlashcardNotFoundException(id));


        if (!flashcard.getUser().getId().equals(userId)) {
            throw new FlashcardNotFoundException(id);
        }

        Instant now = Instant.now();

        FlashcardEditLease lease = leaseRepo.findById(id).orElse(null);

        //Controlliamo se la flashcard è condivisa con qualche gruppo
        boolean shared = !shareRepo.findAllByFlashcard_Id(id).isEmpty();

        boolean active = lease != null && !lease.isExpired(now);

        //Controlliamo che la versione inviata sia quella attuale
        if (request.version() != null
                && !request.version().equals(flashcard.getVersion())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "La flashcard è stata modificata da un altro utente"
            );
        }

        //Se è condivisa o occupata, serve una sessione valida
        if (shared || active) {
            if (request.version() == null
                    || request.token() == null
                    || request.token().isBlank()) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Versione e token sono obbligatori"
                );
            }

            if (lease == null || lease.isExpired(now)) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Non hai una sessione di modifica attiva"
                );
            }

            String hash = OpaqueTokenGenerator.hash(request.token());

            //Solo il proprietario che possiede la lease può salvare
            if (!lease.getEditor().getId().equals(userId)
                    || lease.getShareEditor() != null
                    || !lease.getTokenHash().equals(hash)) {

                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Non puoi utilizzare questa sessione"
                );
            }
        }

        flashcard.updateContent(
                request.question().trim(),
                request.answer().trim()
        );

        Flashcard updatedFlashcard = flashcardRepository.saveAndFlush(flashcard);

        return toResponse(updatedFlashcard);
    }

    public void deleteFlashcard(Long id) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        Flashcard flashcard = flashcardRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new FlashcardNotFoundException(id));

        //Controllo l'appartenenza all'utente
        if (!flashcard.getUser().getId().equals(userId)) {
            throw new FlashcardNotFoundException(id);
        }

        flashcardRepository.delete(flashcard);
    }

    public FlashcardResponse duplicateFlashcard(Long id) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        Flashcard original = flashcardRepository
                .findByIdAndUser_Id(id, userId)
                .orElseThrow(()-> new FlashcardNotFoundException(id));

        Flashcard duplicate = new Flashcard(
                original.getUser(),
                original.getSubject(),
                original.getQuestion(),
                original.getAnswer()
        );

        Flashcard savedDuplicate = flashcardRepository.save(duplicate);

        return toResponse(savedDuplicate);
    }

    //Restituiamo i dati della flashcard con la versione attuale
    private FlashcardResponse toResponse(Flashcard flashcard) {

        return new FlashcardResponse(
                flashcard.getId(),
                flashcard.getSubject() != null
                        ? flashcard.getSubject().getId() : null,
                flashcard.getQuestion(),
                flashcard.getAnswer(),
                flashcard.getCreatedAt(),
                flashcard.getUpdatedAt(),
                flashcard.getVersion()
        );
    }
}
