package it.domrita.meevy.flashcard.service;
import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.common.security.OpaqueTokenGenerator;
import it.domrita.meevy.flashcard.dto.*;
import it.domrita.meevy.flashcard.exception.FlashcardNotFoundException;
import it.domrita.meevy.flashcard.model.Flashcard;
import it.domrita.meevy.flashcard.model.FlashcardShare;
import it.domrita.meevy.flashcard.model.FlashcardShareEditor;
import it.domrita.meevy.flashcard.model.FlashcardEditLease;
import it.domrita.meevy.flashcard.repository.FlashcardRepository;
import it.domrita.meevy.flashcard.repository.FlashcardShareEditorRepository;
import it.domrita.meevy.flashcard.repository.FlashcardShareRepository;
import it.domrita.meevy.flashcard.repository.FlashcardEditLeaseRepository;
import it.domrita.meevy.group.exception.GroupAccessDeniedException;
import it.domrita.meevy.group.exception.GroupNotFoundException;
import it.domrita.meevy.group.model.GroupMembership;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.group.repository.GroupMembershipRepository;
import it.domrita.meevy.group.repository.StudyGroupRepository;
import it.domrita.meevy.subject.exception.SubjectNotFoundException;
import it.domrita.meevy.subject.model.Subject;
import it.domrita.meevy.subject.repository.SubjectRepository;
import it.domrita.meevy.user.model.User;
import it.domrita.meevy.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


@Service
@RequiredArgsConstructor
@Transactional
public class FlashcardShareService {

    private final FlashcardShareRepository shareRepo;
    private final FlashcardShareEditorRepository editorRepo;
    private final FlashcardEditLeaseRepository leaseRepo;
    private final FlashcardRepository flashcardRepo;
    private final StudyGroupRepository groupRepo;
    private final GroupMembershipRepository memberRepo;
    private final SubjectRepository subjectRepo;
    private final UserRepository userRepo;
    private final CurrentUserIdProvider currentUser;


    //Condivisione di una o più flashcard con i gruppi scelti
    public List<FlashcardShareResponse> share(FlashcardShareRequest request) {

        Long userId = currentUser.getCurrentUserId();

        User user = userRepo.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Utente non trovato"));

        List<Long> cardIds = request.flashcardIds().stream()
                .distinct()
                .sorted()
                .toList();

        List<Long> groupIds = request.groupIds().stream()
                .distinct()
                .sorted()
                .toList();

        Map<Long, StudyGroup> groups = new HashMap<>();

        //Blocchiamo i gruppi prima di controllare le appartenenze
        for (Long groupId : groupIds) {

            StudyGroup group = groupRepo.findByIdForUpdate(groupId)
                    .orElseThrow(() -> new GroupNotFoundException(groupId));

            if (!memberRepo.existsByGroup_IdAndUser_Id(groupId, userId)) {
                throw new GroupAccessDeniedException("Non fai parte del gruppo");
            }

            groups.put(groupId, group);
        }

        List<Flashcard> cards = new ArrayList<>();

        //Blocchiamo le flashcard e controlliamo che appartengano all'utente
        for (Long cardId : cardIds) {

            Flashcard card = flashcardRepo.findByIdForUpdate(cardId)
                    .orElseThrow(() -> new FlashcardNotFoundException(cardId));

            if (!card.getUser().getId().equals(userId)) {
                throw new FlashcardNotFoundException(cardId);
            }

            cards.add(card);
        }

        List<FlashcardShareResponse> result = new ArrayList<>();

        //Creiamo le condivisioni senza duplicare le flashcard
        for (Flashcard card : cards) {
            for (Long groupId : groupIds) {

                if (shareRepo.existsByFlashcard_IdAndGroup_Id(card.getId(), groupId)) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "Flashcard già condivisa con il gruppo"
                    );
                }

                FlashcardShare share = new FlashcardShare(
                        card,
                        groups.get(groupId),
                        user
                );

                result.add(toShare(shareRepo.save(share)));
            }
        }

        return result;
    }


    //Recuperiamo i gruppi in cui l'utente ha condiviso la flashcard
    @Transactional(readOnly = true)
    public List<FlashcardShareResponse> getShares(Long cardId) {

        Long userId = currentUser.getCurrentUserId();

        flashcardRepo.findByIdAndUser_Id(cardId, userId)
                .orElseThrow(() -> new FlashcardNotFoundException(cardId));

        return shareRepo.findAllByFlashcard_Id(cardId)
                .stream()
                .map(this::toShare)
                .toList();
    }


    //Eliminiamo la condivisione da un gruppo
    public void removeShare(Long cardId, Long groupId) {

        Long userId = currentUser.getCurrentUserId();

        groupRepo.findByIdForUpdate(groupId)
                .orElseThrow(() -> new GroupNotFoundException(groupId));

        flashcardRepo.findByIdAndUser_Id(cardId, userId)
                .orElseThrow(() -> new FlashcardNotFoundException(cardId));

        FlashcardShare share = shareRepo
                .findByFlashcard_IdAndGroup_Id(cardId, groupId)
                .orElseThrow(() -> new FlashcardNotFoundException(cardId));

        shareRepo.delete(share);
    }


    //Recuperiamo le flashcard condivise con il gruppo
    @Transactional(readOnly = true)
    public List<GroupFlashcardResponse> getGroupFlashcards(Long groupId) {

        Long userId = currentUser.getCurrentUserId();

        GroupMembership membership = requireMember(groupId, userId);

        return shareRepo.findAllByGroup_Id(groupId)
                .stream()
                .map(share -> toGroup(share, membership, userId))
                .toList();
    }


    //Recuperiamo una singola flashcard condivisa
    @Transactional(readOnly = true)
    public GroupFlashcardResponse getGroupFlashcard(Long groupId, Long cardId) {

        Long userId = currentUser.getCurrentUserId();

        GroupMembership membership = requireMember(groupId, userId);

        FlashcardShare share = shareRepo
                .findByFlashcard_IdAndGroup_Id(cardId, groupId)
                .orElseThrow(() -> new FlashcardNotFoundException(cardId));

        return toGroup(share, membership, userId);
    }


    //Modifichiamo una flashcard condivisa controllando i permessi
    public GroupFlashcardResponse updateGroupFlashcard(
            Long groupId,
            Long cardId,
            FlashcardUpdateRequest request
    ) {

        Long userId = currentUser.getCurrentUserId();

        //Blocchiamo il gruppo prima di controllare gli Editor
        groupRepo.findByIdForUpdate(groupId)
                .orElseThrow(() -> new GroupNotFoundException(groupId));

        GroupMembership member = memberRepo
                .findByGroup_IdAndUser_Id(groupId, userId)
                .orElseThrow(() -> new GroupAccessDeniedException(
                        "Non fai parte del gruppo"
                ));

        FlashcardShare share = shareRepo
                .findByFlashcard_IdAndGroup_Id(cardId, groupId)
                .orElseThrow(() -> new FlashcardNotFoundException(cardId));

        //Blocchiamo la flashcard mentre viene modificata
        Flashcard card = flashcardRepo.findByIdForUpdate(cardId)
                .orElseThrow(() -> new FlashcardNotFoundException(cardId));

        boolean owner = card.getUser().getId().equals(userId);

        FlashcardShareEditor grant = null;

        //Se non è il proprietario deve avere il permesso Editor
        if (!owner) {

            grant = editorRepo
                    .findByShare_IdAndMembership_Id(
                            share.getId(),
                            member.getId()
                    )
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.FORBIDDEN,
                            "Non hai il permesso Editor"
                    ));
        }

        //Controlliamo che siano presenti versione e token
        if (request.version() == null
                || request.token() == null
                || request.token().isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Versione e token sono obbligatori"
            );
        }

        //Evitiamo di modificare una versione ormai vecchia
        if (!request.version().equals(card.getVersion())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "La flashcard è stata modificata da un altro utente"
            );
        }

        FlashcardEditLease lease = leaseRepo.findById(cardId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Non hai una sessione di modifica attiva"
                ));

        if (lease.isExpired(Instant.now())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "La sessione di modifica è scaduta"
            );
        }

        String hash = OpaqueTokenGenerator.hash(request.token());

        //Controlliamo che la sessione appartenga all'utente
        if (!lease.getEditor().getId().equals(userId)
                || !lease.getTokenHash().equals(hash)) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Non puoi utilizzare questa sessione"
            );
        }

        //Controlliamo che la sessione utilizzi il permesso corretto
        if (owner) {
            if (lease.getShareEditor() != null) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Sessione non valida per il proprietario"
                );
            }
        } else {
            if (lease.getShareEditor() == null
                    || !lease.getShareEditor().getId().equals(grant.getId())) {

                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "La sessione non appartiene a questo Editor"
                );
            }
        }

        //Salviamo il nuovo contenuto della flashcard originale
        card.updateContent(
                request.question().trim(),
                request.answer().trim()
        );

        flashcardRepo.saveAndFlush(card);

        return toGroup(share, member, userId);
    }


    //Copiamo una flashcard condivisa in una materia personale
    public FlashcardResponse duplicate(
            Long groupId,
            Long cardId,
            FlashcardDuplicateRequest request
    ) {

        Long userId = currentUser.getCurrentUserId();

        groupRepo.findByIdForUpdate(groupId)
                .orElseThrow(() -> new GroupNotFoundException(groupId));

        if (!memberRepo.existsByGroup_IdAndUser_Id(groupId, userId)) {
            throw new GroupAccessDeniedException("Non fai parte del gruppo");
        }

        FlashcardShare share = shareRepo
                .findByFlashcard_IdAndGroup_Id(cardId, groupId)
                .orElseThrow(() -> new FlashcardNotFoundException(cardId));

        Subject subject = subjectRepo
                .findByIdAndUser_Id(request.subjectId(), userId)
                .orElseThrow(() -> new SubjectNotFoundException(request.subjectId()));

        User user = userRepo.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Utente non trovato"));

        Flashcard original = share.getFlashcard();

        Flashcard copy = new Flashcard(
                user,
                subject,
                original.getQuestion(),
                original.getAnswer()
        );

        Flashcard saved = flashcardRepo.save(copy);

        return new FlashcardResponse(
                saved.getId(),
                subject.getId(),
                saved.getQuestion(),
                saved.getAnswer(),
                saved.getCreatedAt(),
                saved.getUpdatedAt(),
                saved.getVersion()
        );
    }


    //Controlliamo che l'utente faccia parte del gruppo
    private GroupMembership requireMember(Long groupId, Long userId) {

        groupRepo.findById(groupId)
                .orElseThrow(() -> new GroupNotFoundException(groupId));

        return memberRepo.findByGroup_IdAndUser_Id(groupId, userId)
                .orElseThrow(() ->
                        new GroupAccessDeniedException("Non fai parte del gruppo")
                );
    }


    //Prepariamo la risposta con i dati della condivisione
    private FlashcardShareResponse toShare(FlashcardShare share) {

        return new FlashcardShareResponse(
                share.getId(),
                share.getFlashcard().getId(),
                share.getGroup().getId(),
                share.getGroup().getName(),
                share.getSharedBy().getId(),
                share.getSharedAt()
        );
    }


    //Prepariamo la flashcard che viene mostrata nel gruppo
    private GroupFlashcardResponse toGroup(
            FlashcardShare share,
            GroupMembership membership,
            Long userId
    ) {

        Flashcard card = share.getFlashcard();

        boolean owner = card.getUser().getId().equals(userId);

        boolean canEdit = owner || editorRepo
                .existsByShare_IdAndMembership_Id(share.getId(), membership.getId());

        return new GroupFlashcardResponse(
                card.getId(),
                card.getUser().getId(),
                card.getQuestion(),
                card.getAnswer(),
                card.getVersion(),
                owner,
                canEdit,
                card.getUpdatedAt()
        );
    }
}