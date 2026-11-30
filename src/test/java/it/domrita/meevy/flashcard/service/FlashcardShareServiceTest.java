package it.domrita.meevy.flashcard.service;
import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.common.security.OpaqueTokenGenerator;
import it.domrita.meevy.flashcard.dto.*;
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
import it.domrita.meevy.group.model.GroupMembership;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.group.repository.GroupMembershipRepository;
import it.domrita.meevy.group.repository.StudyGroupRepository;
import it.domrita.meevy.subject.exception.SubjectNotFoundException;
import it.domrita.meevy.subject.model.Subject;
import it.domrita.meevy.subject.repository.SubjectRepository;
import it.domrita.meevy.user.model.User;
import it.domrita.meevy.user.repository.UserRepository;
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
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;


@ExtendWith(MockitoExtension.class)
public class FlashcardShareServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long OTHER_ID = 2L;
    private static final Long GROUP_ID = 10L;
    private static final Long CARD_ID = 20L;
    private static final Long SHARE_ID = 30L;
    private static final Long MEMBER_ID = 40L;
    private static final Long SUBJECT_ID = 50L;

    private static final String TOKEN = "token-di-prova";

    @Mock
    private FlashcardShareRepository shareRepo;

    @Mock
    private FlashcardShareEditorRepository editorRepo;

    @Mock
    private FlashcardEditLeaseRepository leaseRepo;

    @Mock
    private FlashcardRepository flashcardRepo;

    @Mock
    private StudyGroupRepository groupRepo;

    @Mock
    private GroupMembershipRepository memberRepo;

    @Mock
    private SubjectRepository subjectRepo;

    @Mock
    private UserRepository userRepo;

    @Mock
    private CurrentUserIdProvider currentUser;

    @Mock
    private User user;

    @Mock
    private User owner;

    @Mock
    private StudyGroup group;

    @Mock
    private GroupMembership member;

    @Mock
    private FlashcardEditLease lease;

    @Mock
    private FlashcardShareEditor grant;

    @Mock
    private Subject subject;

    @InjectMocks
    private FlashcardShareService service;


    //Creiamo una flashcard per i test
    private Flashcard creaCard(Long version) {

        Flashcard card = new Flashcard(
                owner,
                null,
                "Prima domanda",
                "Prima risposta"
        );

        ReflectionTestUtils.setField(card, "id", CARD_ID);
        ReflectionTestUtils.setField(card, "version", version);

        return card;
    }


    //Prepariamo una condivisione senza salvarla nel database
    private FlashcardShare creaShare(Flashcard card) {

        FlashcardShare share = new FlashcardShare(card, group, user);

        ReflectionTestUtils.setField(share, "id", SHARE_ID);
        ReflectionTestUtils.setField(
                share,
                "sharedAt",
                Instant.parse("2026-11-10T10:00:00Z")
        );

        return share;
    }


    //Prepariamo i dati per condividere una flashcard
    private void preparaCondivisione(Flashcard card) {

        when(currentUser.getCurrentUserId()).thenReturn(USER_ID);
        when(userRepo.findById(USER_ID)).thenReturn(Optional.of(user));

        when(groupRepo.findByIdForUpdate(GROUP_ID))
                .thenReturn(Optional.of(group));

        when(memberRepo.existsByGroup_IdAndUser_Id(GROUP_ID, USER_ID))
                .thenReturn(true);

        when(flashcardRepo.findByIdForUpdate(CARD_ID))
                .thenReturn(Optional.of(card));
    }


    //Prepariamo l'accesso di un membro al gruppo
    private void accessoGruppo() {

        when(currentUser.getCurrentUserId()).thenReturn(USER_ID);

        when(groupRepo.findById(GROUP_ID))
                .thenReturn(Optional.of(group));

        when(memberRepo.findByGroup_IdAndUser_Id(GROUP_ID, USER_ID))
                .thenReturn(Optional.of(member));
    }

    //Prepariamo l'accesso al gruppo per duplicare una flashcard
    private void accessoDuplicazione() {

        when(currentUser.getCurrentUserId()).thenReturn(USER_ID);

        when(groupRepo.findByIdForUpdate(GROUP_ID))
                .thenReturn(Optional.of(group));

        when(memberRepo.existsByGroup_IdAndUser_Id(GROUP_ID, USER_ID))
                .thenReturn(true);
    }


    //Prepariamo i dati per modificare una flashcard condivisa
    private void accessoModifica(Flashcard card, FlashcardShare share) {

        when(currentUser.getCurrentUserId()).thenReturn(USER_ID);

        when(groupRepo.findByIdForUpdate(GROUP_ID))
                .thenReturn(Optional.of(group));

        when(memberRepo.findByGroup_IdAndUser_Id(GROUP_ID, USER_ID))
                .thenReturn(Optional.of(member));

        when(shareRepo.findByFlashcard_IdAndGroup_Id(CARD_ID, GROUP_ID))
                .thenReturn(Optional.of(share));

        when(flashcardRepo.findByIdForUpdate(CARD_ID))
                .thenReturn(Optional.of(card));
    }


    //Assegniamo all'utente il permesso Editor
    private void permessoEditor() {

        when(owner.getId()).thenReturn(OTHER_ID);
        when(member.getId()).thenReturn(MEMBER_ID);

        when(editorRepo.findByShare_IdAndMembership_Id(SHARE_ID, MEMBER_ID))
                .thenReturn(Optional.of(grant));
    }


    //Prepariamo una sessione di modifica valida
    private void sessioneValida() {

        when(leaseRepo.findById(CARD_ID))
                .thenReturn(Optional.of(lease));

        when(lease.getEditor()).thenReturn(user);
        when(user.getId()).thenReturn(USER_ID);

        when(lease.getTokenHash())
                .thenReturn(OpaqueTokenGenerator.hash(TOKEN));
    }


    @Test //Condivisione corretta della flashcard
    void share_TestSuccess() {

        Flashcard card = creaCard(0L);

        FlashcardShareRequest request = new FlashcardShareRequest(
                List.of(CARD_ID, CARD_ID),
                List.of(GROUP_ID, GROUP_ID)
        );

        preparaCondivisione(card);

        when(owner.getId()).thenReturn(USER_ID);
        when(user.getId()).thenReturn(USER_ID);

        when(group.getId()).thenReturn(GROUP_ID);
        when(group.getName()).thenReturn("Gruppo Java");

        //Simuliamo il salvataggio della condivisione
        when(shareRepo.save(any(FlashcardShare.class)))
                .thenAnswer(inv -> {

                    FlashcardShare share = inv.getArgument(0);

                    ReflectionTestUtils.setField(share, "id", SHARE_ID);

                    return share;
                });

        List<FlashcardShareResponse> result = service.share(request);

        assertEquals(1, result.size());
        assertEquals(SHARE_ID, result.get(0).id());
        assertEquals(CARD_ID, result.get(0).flashcardId());
        assertEquals(GROUP_ID, result.get(0).groupId());
        assertEquals("Gruppo Java", result.get(0).groupName());

        //Controlliamo che la condivisione venga salvata una sola volta
        verify(shareRepo, times(1)).save(any(FlashcardShare.class));
    }


    @Test //Un utente esterno non può condividere nel gruppo
    void share_TestNotMember() {

        FlashcardShareRequest request = new FlashcardShareRequest(
                List.of(CARD_ID),
                List.of(GROUP_ID)
        );

        when(currentUser.getCurrentUserId()).thenReturn(USER_ID);
        when(userRepo.findById(USER_ID)).thenReturn(Optional.of(user));

        when(groupRepo.findByIdForUpdate(GROUP_ID))
                .thenReturn(Optional.of(group));

        assertThrows(
                GroupAccessDeniedException.class,
                () -> service.share(request)
        );

        verify(shareRepo, never()).save(any());
    }


    @Test //Non possiamo condividere la flashcard di un altro utente
    void share_TestNotOwner() {

        Flashcard card = creaCard(0L);

        FlashcardShareRequest request = new FlashcardShareRequest(
                List.of(CARD_ID),
                List.of(GROUP_ID)
        );

        preparaCondivisione(card);

        when(owner.getId()).thenReturn(OTHER_ID);

        assertThrows(
                FlashcardNotFoundException.class,
                () -> service.share(request)
        );

        verify(shareRepo, never()).save(any());
    }


    @Test //Non condividiamo due volte la stessa flashcard
    void share_TestAlreadyShared() {

        Flashcard card = creaCard(0L);

        FlashcardShareRequest request = new FlashcardShareRequest(
                List.of(CARD_ID),
                List.of(GROUP_ID)
        );

        preparaCondivisione(card);

        when(owner.getId()).thenReturn(USER_ID);

        when(shareRepo.existsByFlashcard_IdAndGroup_Id(CARD_ID, GROUP_ID))
                .thenReturn(true);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.share(request)
        );

        assertEquals(409, ex.getStatusCode().value());

        verify(shareRepo, never()).save(any());
    }


    @Test //Recuperiamo le condivisioni della nostra flashcard
    void getShares_TestSuccess() {

        Flashcard card = creaCard(0L);
        FlashcardShare share = creaShare(card);

        when(currentUser.getCurrentUserId()).thenReturn(USER_ID);

        when(flashcardRepo.findByIdAndUser_Id(CARD_ID, USER_ID))
                .thenReturn(Optional.of(card));

        when(shareRepo.findAllByFlashcard_Id(CARD_ID))
                .thenReturn(List.of(share));

        when(group.getId()).thenReturn(GROUP_ID);
        when(group.getName()).thenReturn("Gruppo Java");
        when(user.getId()).thenReturn(USER_ID);

        List<FlashcardShareResponse> result = service.getShares(CARD_ID);

        assertEquals(1, result.size());
        assertEquals(CARD_ID, result.get(0).flashcardId());
        assertEquals(GROUP_ID, result.get(0).groupId());
        assertEquals(USER_ID, result.get(0).sharedByUserId());
    }


    @Test //Non recuperiamo le condivisioni di una flashcard non nostra
    void getShares_TestNotOwner() {

        when(currentUser.getCurrentUserId()).thenReturn(USER_ID);

        when(flashcardRepo.findByIdAndUser_Id(CARD_ID, USER_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                FlashcardNotFoundException.class,
                () -> service.getShares(CARD_ID)
        );

        verifyNoInteractions(shareRepo);
    }


    @Test //Eliminazione corretta di una condivisione
    void removeShare_TestSuccess() {

        Flashcard card = creaCard(0L);
        FlashcardShare share = creaShare(card);

        when(currentUser.getCurrentUserId()).thenReturn(USER_ID);

        when(groupRepo.findByIdForUpdate(GROUP_ID))
                .thenReturn(Optional.of(group));

        when(flashcardRepo.findByIdAndUser_Id(CARD_ID, USER_ID))
                .thenReturn(Optional.of(card));

        when(shareRepo.findByFlashcard_IdAndGroup_Id(CARD_ID, GROUP_ID))
                .thenReturn(Optional.of(share));

        service.removeShare(CARD_ID, GROUP_ID);

        verify(shareRepo).delete(share);
        verify(flashcardRepo, never()).delete(any());
    }


    @Test //Un membro senza permesso Editor può solo visualizzare
    void getGroupFlashcards_TestViewer() {

        Flashcard card = creaCard(2L);
        FlashcardShare share = creaShare(card);

        accessoGruppo();

        when(owner.getId()).thenReturn(OTHER_ID);
        when(member.getId()).thenReturn(MEMBER_ID);

        when(shareRepo.findAllByGroup_Id(GROUP_ID))
                .thenReturn(List.of(share));

        List<GroupFlashcardResponse> result =
                service.getGroupFlashcards(GROUP_ID);

        assertEquals(1, result.size());
        assertEquals(CARD_ID, result.get(0).flashcardId());
        assertFalse(result.get(0).owner());
        assertFalse(result.get(0).canEdit());

        verify(editorRepo)
                .existsByShare_IdAndMembership_Id(SHARE_ID, MEMBER_ID);
    }


    @Test //Un membro Editor può modificare la flashcard
    void getGroupFlashcard_TestEditor() {

        Flashcard card = creaCard(2L);
        FlashcardShare share = creaShare(card);

        accessoGruppo();

        when(owner.getId()).thenReturn(OTHER_ID);
        when(member.getId()).thenReturn(MEMBER_ID);

        when(shareRepo.findByFlashcard_IdAndGroup_Id(CARD_ID, GROUP_ID))
                .thenReturn(Optional.of(share));

        when(editorRepo.existsByShare_IdAndMembership_Id(SHARE_ID, MEMBER_ID))
                .thenReturn(true);

        GroupFlashcardResponse response =
                service.getGroupFlashcard(GROUP_ID, CARD_ID);

        assertFalse(response.owner());
        assertTrue(response.canEdit());
        assertEquals(2L, response.version());
    }


    @Test //Il proprietario può sempre modificare la sua flashcard
    void getGroupFlashcard_TestOwner() {

        Flashcard card = creaCard(1L);
        FlashcardShare share = creaShare(card);

        accessoGruppo();

        when(owner.getId()).thenReturn(USER_ID);

        when(shareRepo.findByFlashcard_IdAndGroup_Id(CARD_ID, GROUP_ID)).thenReturn(Optional.of(share));

        GroupFlashcardResponse response =
                service.getGroupFlashcard(GROUP_ID, CARD_ID);

        assertTrue(response.owner());
        assertTrue(response.canEdit());

        verifyNoInteractions(editorRepo);
    }


    @Test //Un utente esterno non può vedere le flashcard del gruppo
    void getGroupFlashcards_TestNotMember() {

        when(currentUser.getCurrentUserId()).thenReturn(USER_ID);

        when(groupRepo.findById(GROUP_ID)).thenReturn(Optional.of(group));

        assertThrows(
                GroupAccessDeniedException.class,
                () -> service.getGroupFlashcards(GROUP_ID)
        );

        verify(shareRepo, never()).findAllByGroup_Id(anyLong());
    }


    @Test //Modifica corretta di una flashcard da parte di un Editor
    void updateGroupFlashcard_TestEditorSuccess() {

        Flashcard card = creaCard(3L);
        FlashcardShare share = creaShare(card);

        FlashcardUpdateRequest request = new FlashcardUpdateRequest(
                "  Nuova domanda  ",
                "  Nuova risposta  ",
                3L,
                TOKEN
        );

        accessoModifica(card, share);
        permessoEditor();
        sessioneValida();

        when(lease.getShareEditor()).thenReturn(grant);
        when(grant.getId()).thenReturn(60L);

        when(editorRepo.existsByShare_IdAndMembership_Id(SHARE_ID, MEMBER_ID))
                .thenReturn(true);

        GroupFlashcardResponse response =
                service.updateGroupFlashcard(GROUP_ID, CARD_ID, request);

        assertEquals("Nuova domanda", card.getQuestion());
        assertEquals("Nuova risposta", card.getAnswer());

        assertTrue(response.canEdit());
        assertFalse(response.owner());

        verify(flashcardRepo).saveAndFlush(card);
    }


    @Test //Un Viewer non può modificare la flashcard
    void updateGroupFlashcard_TestViewerDenied() {

        Flashcard card = creaCard(3L);
        FlashcardShare share = creaShare(card);

        FlashcardUpdateRequest request = new FlashcardUpdateRequest(
                "Nuova domanda",
                "Nuova risposta",
                3L,
                TOKEN
        );

        accessoModifica(card, share);

        when(owner.getId()).thenReturn(OTHER_ID);
        when(member.getId()).thenReturn(MEMBER_ID);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.updateGroupFlashcard(GROUP_ID, CARD_ID, request)
        );

        assertEquals(403, ex.getStatusCode().value());

        verify(flashcardRepo, never()).saveAndFlush(any());
    }


    @Test //Non possiamo modificare senza il token
    void updateGroupFlashcard_TestMissingToken() {

        Flashcard card = creaCard(3L);
        FlashcardShare share = creaShare(card);

        FlashcardUpdateRequest request = new FlashcardUpdateRequest(
                "Nuova domanda",
                "Nuova risposta",
                3L,
                null
        );

        accessoModifica(card, share);
        permessoEditor();

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.updateGroupFlashcard(GROUP_ID, CARD_ID, request)
        );

        assertEquals(400, ex.getStatusCode().value());

        verifyNoInteractions(leaseRepo);
    }


    @Test //Non possiamo modificare una versione vecchia
    void updateGroupFlashcard_TestOldVersion() {

        Flashcard card = creaCard(5L);
        FlashcardShare share = creaShare(card);

        FlashcardUpdateRequest request = new FlashcardUpdateRequest(
                "Nuova domanda",
                "Nuova risposta",
                3L,
                TOKEN
        );

        accessoModifica(card, share);
        permessoEditor();

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.updateGroupFlashcard(GROUP_ID, CARD_ID, request)
        );

        assertEquals(409, ex.getStatusCode().value());

        verify(flashcardRepo, never()).saveAndFlush(any());
    }


    @Test //Una sessione scaduta non permette modifiche
    void updateGroupFlashcard_TestExpiredLease() {

        Flashcard card = creaCard(3L);
        FlashcardShare share = creaShare(card);

        FlashcardUpdateRequest request = new FlashcardUpdateRequest(
                "Nuova domanda",
                "Nuova risposta",
                3L,
                TOKEN
        );

        accessoModifica(card, share);
        permessoEditor();

        when(leaseRepo.findById(CARD_ID)).thenReturn(Optional.of(lease));

        when(lease.isExpired(any(Instant.class))).thenReturn(true);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.updateGroupFlashcard(GROUP_ID, CARD_ID, request)
        );

        assertEquals(409, ex.getStatusCode().value());

        verify(flashcardRepo, never()).saveAndFlush(any());
    }


    @Test //Non possiamo usare il token di un'altra sessione
    void updateGroupFlashcard_TestWrongToken() {

        Flashcard card = creaCard(3L);
        FlashcardShare share = creaShare(card);

        FlashcardUpdateRequest request = new FlashcardUpdateRequest(
                "Nuova domanda",
                "Nuova risposta",
                3L,
                "token-sbagliato"
        );

        accessoModifica(card, share);
        permessoEditor();
        sessioneValida();

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.updateGroupFlashcard(GROUP_ID, CARD_ID, request)
        );

        assertEquals(403, ex.getStatusCode().value());

        verify(flashcardRepo, never()).saveAndFlush(any());
    }


    @Test //Il proprietario può modificare con la propria sessione
    void updateGroupFlashcard_TestOwnerSuccess() {

        Flashcard card = creaCard(3L);
        FlashcardShare share = creaShare(card);

        FlashcardUpdateRequest request = new FlashcardUpdateRequest(
                "Domanda modificata",
                "Risposta modificata",
                3L,
                TOKEN
        );

        accessoModifica(card, share);

        when(owner.getId()).thenReturn(USER_ID);

        sessioneValida();

        GroupFlashcardResponse response =
                service.updateGroupFlashcard(GROUP_ID, CARD_ID, request);

        assertTrue(response.owner());
        assertTrue(response.canEdit());
        assertEquals("Domanda modificata", card.getQuestion());

        verify(flashcardRepo).saveAndFlush(card);
    }


    @Test //Copiamo una flashcard condivisa nella materia personale
    void duplicate_TestSuccess() {

        Flashcard original = creaCard(2L);
        FlashcardShare share = creaShare(original);

        FlashcardDuplicateRequest request =
                new FlashcardDuplicateRequest(SUBJECT_ID);

        accessoDuplicazione();

        when(shareRepo.findByFlashcard_IdAndGroup_Id(CARD_ID, GROUP_ID)).thenReturn(Optional.of(share));

        when(subjectRepo.findByIdAndUser_Id(SUBJECT_ID, USER_ID)).thenReturn(Optional.of(subject));

        when(userRepo.findById(USER_ID)).thenReturn(Optional.of(user));

        when(subject.getId()).thenReturn(SUBJECT_ID);

        Instant now = Instant.parse("2026-11-12T10:00:00Z");

        //Simuliamo il salvataggio della copia personale
        when(flashcardRepo.save(any(Flashcard.class)))
                .thenAnswer(inv -> {

                    Flashcard copy = inv.getArgument(0);

                    ReflectionTestUtils.setField(copy, "id", 80L);
                    ReflectionTestUtils.setField(copy, "version", 0L);
                    ReflectionTestUtils.setField(copy, "createdAt", now);
                    ReflectionTestUtils.setField(copy, "updatedAt", now);

                    return copy;
                });

        FlashcardResponse response =
                service.duplicate(GROUP_ID, CARD_ID, request);

        assertEquals(80L, response.id());
        assertEquals(SUBJECT_ID, response.subjectId());
        assertEquals("Prima domanda", response.question());
        assertEquals("Prima risposta", response.answer());

        //Controlliamo che sia una flashcard nuova
        ArgumentCaptor<Flashcard> captor =
                ArgumentCaptor.forClass(Flashcard.class);

        verify(flashcardRepo).save(captor.capture());

        Flashcard copy = captor.getValue();

        assertNotSame(original, copy);
        assertSame(user, copy.getUser());
        assertSame(subject, copy.getSubject());
    }


    @Test //Un utente esterno non può duplicare dal gruppo
    void duplicate_TestNotMember() {

        FlashcardDuplicateRequest request =
                new FlashcardDuplicateRequest(SUBJECT_ID);

        when(currentUser.getCurrentUserId()).thenReturn(USER_ID);

        when(groupRepo.findByIdForUpdate(GROUP_ID)).thenReturn(Optional.of(group));

        assertThrows(
                GroupAccessDeniedException.class,
                () -> service.duplicate(GROUP_ID, CARD_ID, request)
        );

        verify(flashcardRepo, never()).save(any());
    }


    @Test //Non possiamo copiare in una materia di un altro utente
    void duplicate_TestSubjectNotFound() {

        Flashcard original = creaCard(2L);
        FlashcardShare share = creaShare(original);

        FlashcardDuplicateRequest request =
                new FlashcardDuplicateRequest(SUBJECT_ID);

        accessoDuplicazione();


        when(shareRepo.findByFlashcard_IdAndGroup_Id(CARD_ID, GROUP_ID)).thenReturn(Optional.of(share));

        when(subjectRepo.findByIdAndUser_Id(SUBJECT_ID, USER_ID)).thenReturn(Optional.empty());

        assertThrows(
                SubjectNotFoundException.class,
                () -> service.duplicate(GROUP_ID, CARD_ID, request)
        );

        verify(flashcardRepo, never()).save(any());
    }
}