package it.domrita.meevy.flashcard.service;
import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.flashcard.dto.FlashcardEditorResponse;
import it.domrita.meevy.flashcard.exception.FlashcardNotFoundException;
import it.domrita.meevy.flashcard.model.Flashcard;
import it.domrita.meevy.flashcard.model.FlashcardShare;
import it.domrita.meevy.flashcard.model.FlashcardShareEditor;
import it.domrita.meevy.flashcard.repository.FlashcardRepository;
import it.domrita.meevy.flashcard.repository.FlashcardShareEditorRepository;
import it.domrita.meevy.flashcard.repository.FlashcardShareRepository;
import it.domrita.meevy.group.model.GroupMembership;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.group.repository.GroupMembershipRepository;
import it.domrita.meevy.group.repository.StudyGroupRepository;
import it.domrita.meevy.user.model.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;


@ExtendWith(MockitoExtension.class)
public class FlashcardEditorServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long EDITOR_ID = 2L;
    private static final Long CARD_ID = 10L;
    private static final Long GROUP_ID = 20L;
    private static final Long SHARE_ID = 30L;
    private static final Long MEMBER_ID = 40L;

    @Mock
    private FlashcardShareEditorRepository editorRepo;

    @Mock
    private FlashcardShareRepository shareRepo;

    @Mock
    private FlashcardRepository flashcardRepo;

    @Mock
    private StudyGroupRepository groupRepo;

    @Mock
    private GroupMembershipRepository memberRepo;

    @Mock
    private CurrentUserIdProvider currentUser;

    @Mock
    private Flashcard card;

    @Mock
    private FlashcardShare share;

    @Mock
    private GroupMembership member;

    @Mock
    private StudyGroup group;

    @Mock
    private User owner;

    @Mock
    private User editorUser;

    @InjectMocks
    private FlashcardEditorService service;


    //Prepariamo il blocco del gruppo
    private void bloccaGruppo() {

        when(groupRepo.findByIdForUpdate(GROUP_ID)).thenReturn(Optional.of(group));
    }


    //Prepariamo una flashcard che appartiene all'utente
    private void preparaShare() {

        when(currentUser.getCurrentUserId()).thenReturn(USER_ID);

        when(flashcardRepo.findByIdAndUser_Id(CARD_ID, USER_ID)).thenReturn(Optional.of(card));

        when(shareRepo.findByFlashcard_IdAndGroup_Id(CARD_ID, GROUP_ID)).thenReturn(Optional.of(share));
    }


    //Prepariamo il membro a cui assegnare il permesso
    private void preparaMembro() {

        when(memberRepo.findByGroup_IdAndUser_Id(GROUP_ID, EDITOR_ID)).thenReturn(Optional.of(member));

        when(share.getId()).thenReturn(SHARE_ID);
        when(member.getId()).thenReturn(MEMBER_ID);
    }


    @Test //Assegnazione corretta del permesso Editor
    void grantEditor_TestSuccess() {

        bloccaGruppo();
        preparaShare();
        preparaMembro();

        when(share.getFlashcard()).thenReturn(card);
        when(card.getUser()).thenReturn(owner);

        service.grantEditor(CARD_ID, GROUP_ID, EDITOR_ID);

        //Controlliamo il permesso passato al repository
        ArgumentCaptor<FlashcardShareEditor> captor =
                ArgumentCaptor.forClass(FlashcardShareEditor.class);

        verify(editorRepo).save(captor.capture());

        FlashcardShareEditor saved = captor.getValue();

        assertSame(share, saved.getShare());
        assertSame(member, saved.getMembership());
        assertSame(owner, saved.getGrantedBy());
    }


    @Test //Il proprietario non deve ricevere il permesso Editor
    void grantEditor_TestOwner() {

        bloccaGruppo();
        preparaShare();

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.grantEditor(CARD_ID, GROUP_ID, USER_ID)
        );

        assertEquals(400, ex.getStatusCode().value());

        verify(editorRepo, never()).save(any());
    }


    @Test //Non assegniamo il permesso a un utente esterno
    void grantEditor_TestMemberNotFound() {

        bloccaGruppo();
        preparaShare();

        when(memberRepo.findByGroup_IdAndUser_Id(GROUP_ID, EDITOR_ID)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.grantEditor(CARD_ID, GROUP_ID, EDITOR_ID)
        );

        assertEquals(404, ex.getStatusCode().value());

        verify(editorRepo, never()).save(any());
    }


    @Test //Non assegniamo due volte lo stesso permesso
    void grantEditor_TestAlreadyEditor() {

        bloccaGruppo();
        preparaShare();
        preparaMembro();

        when(editorRepo.existsByShare_IdAndMembership_Id(SHARE_ID, MEMBER_ID)).thenReturn(true);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.grantEditor(CARD_ID, GROUP_ID, EDITOR_ID)
        );

        assertEquals(409, ex.getStatusCode().value());

        verify(editorRepo, never()).save(any());
    }


    @Test //Non possiamo assegnare Editor su flashcard non nostre
    void grantEditor_TestNotOwner() {

        when(currentUser.getCurrentUserId()).thenReturn(USER_ID);

        bloccaGruppo();

        when(flashcardRepo.findByIdAndUser_Id(CARD_ID, USER_ID)).thenReturn(Optional.empty());

        assertThrows(
                FlashcardNotFoundException.class,
                () -> service.grantEditor(CARD_ID, GROUP_ID, EDITOR_ID)
        );

        verify(editorRepo, never()).save(any());
    }


    @Test //Revoca corretta del permesso Editor
    void revokeEditor_TestSuccess() {

        bloccaGruppo();
        preparaShare();
        preparaMembro();

        when(editorRepo.deleteByShare_IdAndMembership_Id(SHARE_ID, MEMBER_ID)).thenReturn(1L);

        service.revokeEditor(CARD_ID, GROUP_ID, EDITOR_ID);

        //Controlliamo che il permesso venga eliminato
        verify(editorRepo).deleteByShare_IdAndMembership_Id(SHARE_ID, MEMBER_ID);
    }


    @Test //Non possiamo revocare un permesso inesistente
    void revokeEditor_TestPermissionNotFound() {

        bloccaGruppo();
        preparaShare();
        preparaMembro();

        when(editorRepo.deleteByShare_IdAndMembership_Id(SHARE_ID, MEMBER_ID)).thenReturn(0L);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.revokeEditor(CARD_ID, GROUP_ID, EDITOR_ID)
        );

        assertEquals(404, ex.getStatusCode().value());
    }


    @Test //Non possiamo revocare il permesso a un membro inesistente
    void revokeEditor_TestMemberNotFound() {

        bloccaGruppo();
        preparaShare();

        when(memberRepo.findByGroup_IdAndUser_Id(GROUP_ID, EDITOR_ID)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.revokeEditor(CARD_ID, GROUP_ID, EDITOR_ID)
        );

        assertEquals(404, ex.getStatusCode().value());

        verify(editorRepo, never()).deleteByShare_IdAndMembership_Id(anyLong(), anyLong());
    }


    @Test //Recuperiamo gli Editor della flashcard
    void getEditors_TestSuccess() {

        preparaShare();

        when(share.getId()).thenReturn(SHARE_ID);

        Instant now = Instant.parse("2026-11-10T10:00:00Z");

        //Creiamo il permesso usato per il test
        FlashcardShareEditor editor =
                new FlashcardShareEditor(share, member, owner);

        ReflectionTestUtils.setField(editor, "grantedAt", now);

        when(member.getUser()).thenReturn(editorUser);

        when(editorUser.getId()).thenReturn(EDITOR_ID);
        when(editorUser.getFirstName()).thenReturn("Anna");
        when(editorUser.getLastName()).thenReturn("Rossi");

        when(editorRepo.findAllByShare_Id(SHARE_ID)).thenReturn(List.of(editor));

        List<FlashcardEditorResponse> result = service.getEditors(CARD_ID, GROUP_ID);

        assertEquals(1, result.size());

        assertEquals(EDITOR_ID, result.get(0).userId());
        assertEquals("Anna", result.get(0).firstName());
        assertEquals("Rossi", result.get(0).lastName());
        assertEquals(now, result.get(0).grantedAt());
    }


    @Test //Non recuperiamo Editor da una condivisione inesistente
    void getEditors_TestShareNotFound() {

        when(currentUser.getCurrentUserId()).thenReturn(USER_ID);

        when(flashcardRepo.findByIdAndUser_Id(CARD_ID, USER_ID)).thenReturn(Optional.of(card));

        when(shareRepo.findByFlashcard_IdAndGroup_Id(CARD_ID, GROUP_ID)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.getEditors(CARD_ID, GROUP_ID)
        );

        assertEquals(404, ex.getStatusCode().value());

        verifyNoInteractions(editorRepo);
    }
}