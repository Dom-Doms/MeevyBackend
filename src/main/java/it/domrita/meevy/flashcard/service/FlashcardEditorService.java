package it.domrita.meevy.flashcard.service;
import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.flashcard.dto.FlashcardEditorResponse;
import it.domrita.meevy.flashcard.exception.FlashcardNotFoundException;
import it.domrita.meevy.flashcard.model.FlashcardShare;
import it.domrita.meevy.flashcard.model.FlashcardShareEditor;
import it.domrita.meevy.flashcard.repository.FlashcardRepository;
import it.domrita.meevy.flashcard.repository.FlashcardShareEditorRepository;
import it.domrita.meevy.flashcard.repository.FlashcardShareRepository;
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
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class FlashcardEditorService {

    private final FlashcardShareEditorRepository editorRepo;
    private final FlashcardShareRepository shareRepo;
    private final FlashcardRepository flashcardRepo;
    private final StudyGroupRepository groupRepo;
    private final GroupMembershipRepository memberRepo;
    private final CurrentUserIdProvider currentUser;


    //Assegniamo il permesso Editor a un membro del gruppo
    public void grantEditor(Long cardId, Long groupId, Long memberId) {

        Long userId = currentUser.getCurrentUserId();

        //Blocchiamo il gruppo mentre controlliamo i permessi
        groupRepo.findByIdForUpdate(groupId)
                .orElseThrow(() -> new GroupNotFoundException(groupId));

        FlashcardShare share = requireOwnedShare(cardId, groupId, userId);

        //Il proprietario può già modificare la sua flashcard
        if (userId.equals(memberId)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Il proprietario può già modificare la flashcard"
            );
        }

        //Controlliamo che l'utente scelto faccia parte del gruppo
        GroupMembership member = memberRepo
                .findByGroup_IdAndUser_Id(groupId, memberId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Membro non trovato"
                ));

        //Evitiamo di assegnare due volte lo stesso permesso
        if (editorRepo.existsByShare_IdAndMembership_Id(
                share.getId(), member.getId())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Il membro ha già il permesso Editor"
            );
        }

        FlashcardShareEditor editor = new FlashcardShareEditor(
                share,
                member,
                share.getFlashcard().getUser()
        );

        editorRepo.save(editor);
    }


    //Togliamo il permesso Editor a un membro del gruppo
    public void revokeEditor(Long cardId, Long groupId, Long memberId) {

        Long userId = currentUser.getCurrentUserId();

        //Blocchiamo il gruppo prima di modificare i permessi
        groupRepo.findByIdForUpdate(groupId)
                .orElseThrow(() -> new GroupNotFoundException(groupId));

        FlashcardShare share = requireOwnedShare(cardId, groupId, userId);

        GroupMembership member = memberRepo
                .findByGroup_IdAndUser_Id(groupId, memberId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Permesso Editor non trovato"
                ));

        //Eliminiamo il permesso associato al membro
        long removed = editorRepo.deleteByShare_IdAndMembership_Id(
                share.getId(),
                member.getId()
        );

        if (removed == 0) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Permesso Editor non trovato"
            );
        }
    }


    //Recuperiamo i membri che possono modificare la flashcard
    @Transactional(readOnly = true)
    public List<FlashcardEditorResponse> getEditors(Long cardId, Long groupId) {

        Long userId = currentUser.getCurrentUserId();

        FlashcardShare share = requireOwnedShare(cardId, groupId, userId);

        return editorRepo.findAllByShare_Id(share.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }


    //Controlliamo che la flashcard appartenga all'utente
    //e che sia condivisa con il gruppo indicato
    private FlashcardShare requireOwnedShare(Long cardId, Long groupId, Long userId) {

        flashcardRepo.findByIdAndUser_Id(cardId, userId)
                .orElseThrow(() -> new FlashcardNotFoundException(cardId));

        return shareRepo.findByFlashcard_IdAndGroup_Id(cardId, groupId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Condivisione non trovata"
                ));
    }


    //Prepariamo i dati dell'Editor da restituire
    private FlashcardEditorResponse toResponse(FlashcardShareEditor editor) {

        User user = editor.getMembership().getUser();

        return new FlashcardEditorResponse(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                editor.getGrantedAt()
        );
    }
}