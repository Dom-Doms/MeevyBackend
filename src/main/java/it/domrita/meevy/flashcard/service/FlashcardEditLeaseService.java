package it.domrita.meevy.flashcard.service;
import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.common.security.OpaqueTokenGenerator;
import it.domrita.meevy.flashcard.dto.FlashcardLeaseResponse;
import it.domrita.meevy.flashcard.dto.LeaseTokenResponse;
import it.domrita.meevy.flashcard.exception.FlashcardNotFoundException;
import it.domrita.meevy.flashcard.model.Flashcard;
import it.domrita.meevy.flashcard.model.FlashcardEditLease;
import it.domrita.meevy.flashcard.model.FlashcardShare;
import it.domrita.meevy.flashcard.model.FlashcardShareEditor;
import it.domrita.meevy.flashcard.repository.FlashcardEditLeaseRepository;
import it.domrita.meevy.flashcard.repository.FlashcardRepository;
import it.domrita.meevy.flashcard.repository.FlashcardShareEditorRepository;
import it.domrita.meevy.flashcard.repository.FlashcardShareRepository;
import it.domrita.meevy.group.exception.GroupAccessDeniedException;
import it.domrita.meevy.group.exception.GroupNotFoundException;
import it.domrita.meevy.group.model.GroupMembership;
import it.domrita.meevy.group.repository.GroupMembershipRepository;
import it.domrita.meevy.group.repository.StudyGroupRepository;
import it.domrita.meevy.user.model.User;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Duration;
import java.time.Instant;

@Service
@RequiredArgsConstructor
@Transactional
public class FlashcardEditLeaseService {

    //La sessione dura due minuti, poi deve essere rinnovata
    private static final Duration LEASE_TIME = Duration.ofMinutes(2);

    private final FlashcardEditLeaseRepository leaseRepo;
    private final FlashcardRepository cardRepo;
    private final FlashcardShareRepository shareRepo;
    private final FlashcardShareEditorRepository editorRepo;
    private final StudyGroupRepository groupRepo;
    private final GroupMembershipRepository memberRepo;
    private final CurrentUserIdProvider currentUser;


    //Il proprietario richiede una sessione per modificare la sua flashcard
    public LeaseTokenResponse acquireOwner(Long cardId) {

        Long userId = currentUser.getCurrentUserId();

        Flashcard card = cardRepo.findByIdForUpdate(cardId)
                .orElseThrow(() -> new FlashcardNotFoundException(cardId));

        if (!card.getUser().getId().equals(userId)) {
            throw new FlashcardNotFoundException(cardId);
        }

        return startLease(card, card.getUser(), null);
    }


    //Un membro richiede una sessione per una flashcard condivisa
    public LeaseTokenResponse acquireGroup(Long groupId, Long cardId) {

        Long userId = currentUser.getCurrentUserId();

        //Blocchiamo il gruppo prima di controllare i permessi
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

        //Blocchiamo anche la flashcard per evitare modifiche contemporanee
        Flashcard card = cardRepo.findByIdForUpdate(cardId)
                .orElseThrow(() -> new FlashcardNotFoundException(cardId));

        FlashcardShareEditor grant = null;

        //Il proprietario non ha bisogno di un permesso Editor
        if (!card.getUser().getId().equals(userId)) {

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

        return startLease(card, member.getUser(), grant);
    }

    //Rinnoviamo la sessione prima che scada
    public LeaseTokenResponse renew(Long cardId, String token) {

        Long userId = currentUser.getCurrentUserId();

        cardRepo.findByIdForUpdate(cardId)
                .orElseThrow(() -> new FlashcardNotFoundException(cardId));

        FlashcardEditLease lease = leaseRepo.findById(cardId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Nessuna sessione attiva"
                ));

        checkHolder(lease, token, userId);

        Instant now = Instant.now();

        if (lease.isExpired(now)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "La sessione è scaduta"
            );
        }

        Instant expiresAt = now.plus(LEASE_TIME);

        lease.renew(now, expiresAt);

        return new LeaseTokenResponse(token, expiresAt);
    }

    //Liberiamo la flashcard quando l'utente termina la modifica
    public void release(Long cardId, String token) {

        Long userId = currentUser.getCurrentUserId();

        cardRepo.findByIdForUpdate(cardId)
                .orElseThrow(() -> new FlashcardNotFoundException(cardId));

        FlashcardEditLease lease = leaseRepo.findById(cardId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Nessuna sessione da liberare"
                ));

        checkHolder(lease, token, userId);

        leaseRepo.delete(lease);
    }

    //Il proprietario controlla se la sua flashcard è occupata
    @Transactional(readOnly = true)
    public FlashcardLeaseResponse getOwnerStatus(Long cardId) {

        Long userId = currentUser.getCurrentUserId();

        cardRepo.findByIdAndUser_Id(cardId, userId)
                .orElseThrow(() -> new FlashcardNotFoundException(cardId));

        return toStatus(cardId);
    }

    //I membri controllano se la flashcard del gruppo è occupata
    @Transactional(readOnly = true)
    public FlashcardLeaseResponse getGroupStatus(Long groupId, Long cardId) {

        Long userId = currentUser.getCurrentUserId();

        groupRepo.findById(groupId)
                .orElseThrow(() -> new GroupNotFoundException(groupId));

        if (!memberRepo.existsByGroup_IdAndUser_Id(groupId, userId)) {
            throw new GroupAccessDeniedException(
                    "Non fai parte del gruppo"
            );
        }

        shareRepo.findByFlashcard_IdAndGroup_Id(cardId, groupId)
                .orElseThrow(() -> new FlashcardNotFoundException(cardId));

        FlashcardLeaseResponse status = toStatus(cardId);

        //Se la modifica arriva da un altro gruppo, non mostriamo chi è
        if (status.active()
                && status.editorUserId() != null
                && !memberRepo.existsByGroup_IdAndUser_Id(
                groupId, status.editorUserId())) {

            return new FlashcardLeaseResponse(
                    cardId,
                    null,
                    true,
                    status.acquiredAt(),
                    status.expiresAt()
            );
        }

        return status;
    }

    //Creiamo una sessione oppure sostituiamo quella scaduta
    private LeaseTokenResponse startLease(
            Flashcard card,
            User user,
            FlashcardShareEditor grant
    ) {

        Instant now = Instant.now();
        Instant expiresAt = now.plus(LEASE_TIME);

        String token = OpaqueTokenGenerator.generate();
        String hash = OpaqueTokenGenerator.hash(token);

        FlashcardEditLease lease = leaseRepo.findById(card.getId())
                .orElse(null);

        if (lease == null) {

            lease = new FlashcardEditLease(
                    card,
                    user,
                    grant,
                    hash,
                    now,
                    expiresAt
            );

            leaseRepo.save(lease);

        } else {

            //Non possiamo sostituire una sessione ancora valida
            if (!lease.isExpired(now)) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "La flashcard è già in modifica"
                );
            }

            lease.replace(
                    user,
                    grant,
                    hash,
                    now,
                    expiresAt
            );
        }

        return new LeaseTokenResponse(token, expiresAt);
    }

    //Controlliamo che il token appartenga all'utente che modifica
    private void checkHolder(
            FlashcardEditLease lease,
            String token,
            Long userId
    ) {

        if (token == null || token.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Token non valido"
            );
        }

        String hash = OpaqueTokenGenerator.hash(token);

        if (!hash.equals(lease.getTokenHash())
                || !lease.getEditor().getId().equals(userId)) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Questa sessione non ti appartiene"
            );
        }

        FlashcardShareEditor grant = lease.getShareEditor();

        if (grant == null) {

            if (!lease.getFlashcard().getUser().getId().equals(userId)) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Non sei il proprietario della flashcard"
                );
            }

        } else {

            Long groupId = grant.getShare().getGroup().getId();
            Long memberId = grant.getMembership().getId();

            //Controlliamo che l'Editor abbia ancora il permesso
            if (!memberRepo.existsByGroup_IdAndUser_Id(groupId, userId)
                    || !grant.getMembership().getUser().getId().equals(userId)
                    || !editorRepo.existsByShare_IdAndMembership_Id(
                    grant.getShare().getId(), memberId)) {

                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Il permesso Editor non è più valido"
                );
            }
        }
    }

    //Prepariamo lo stato della sessione da mostrare agli utenti
    private FlashcardLeaseResponse toStatus(Long cardId) {

        FlashcardEditLease lease = leaseRepo.findById(cardId)
                .orElse(null);

        if (lease == null || lease.isExpired(Instant.now())) {

            return new FlashcardLeaseResponse(
                    cardId,
                    null,
                    false,
                    null,
                    null
            );
        }

        return new FlashcardLeaseResponse(
                cardId,
                lease.getEditor().getId(),
                true,
                lease.getAcquiredAt(),
                lease.getExpiresAt()
        );
    }
}