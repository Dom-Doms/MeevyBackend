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
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;


@ExtendWith(MockitoExtension.class)
public class FlashcardEditLeaseServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long OTHER_ID = 2L;
    private static final Long CARD_ID = 10L;
    private static final Long GROUP_ID = 20L;
    private static final Long SHARE_ID = 30L;
    private static final Long MEMBER_ID = 40L;

    private static final String TOKEN = "token-di-prova";

    @Mock
    private FlashcardEditLeaseRepository leaseRepo;

    @Mock
    private FlashcardRepository cardRepo;

    @Mock
    private FlashcardShareRepository shareRepo;

    @Mock
    private FlashcardShareEditorRepository editorRepo;

    @Mock
    private StudyGroupRepository groupRepo;

    @Mock
    private GroupMembershipRepository memberRepo;

    @Mock
    private CurrentUserIdProvider currentUser;

    @Mock
    private Flashcard card;

    @Mock
    private User owner;

    @Mock
    private User editorUser;

    @Mock
    private StudyGroup group;

    @Mock
    private GroupMembership member;

    @Mock
    private FlashcardShare share;

    @Mock
    private FlashcardShareEditor grant;

    @InjectMocks
    private FlashcardEditLeaseService service;


    //Prepariamo il blocco della flashcard
    private void bloccaCard() {

        when(currentUser.getCurrentUserId()).thenReturn(USER_ID);

        when(cardRepo.findByIdForUpdate(CARD_ID))
                .thenReturn(Optional.of(card));
    }


    //Prepariamo la flashcard del proprietario
    private void preparaOwner() {

        when(card.getUser()).thenReturn(owner);
        when(owner.getId()).thenReturn(USER_ID);
    }


    //Prepariamo l'accesso alla flashcard condivisa
    private void preparaGruppo() {

        when(currentUser.getCurrentUserId()).thenReturn(USER_ID);

        when(groupRepo.findByIdForUpdate(GROUP_ID)).thenReturn(Optional.of(group));

        when(memberRepo.findByGroup_IdAndUser_Id(GROUP_ID, USER_ID)).thenReturn(Optional.of(member));

        when(shareRepo.findByFlashcard_IdAndGroup_Id(CARD_ID, GROUP_ID))
                .thenReturn(Optional.of(share));

        when(cardRepo.findByIdForUpdate(CARD_ID)).thenReturn(Optional.of(card));
    }


    //Creiamo una sessione per i test
    private FlashcardEditLease creaLease(Instant start, Instant end) {

        return new FlashcardEditLease(
                card,
                owner,
                null,
                OpaqueTokenGenerator.hash(TOKEN),
                start,
                end
        );
    }


    @Test //Il proprietario ottiene una nuova sessione di modifica
    void acquireOwner_TestSuccess() {

        bloccaCard();
        preparaOwner();

        when(card.getId()).thenReturn(CARD_ID);

        LeaseTokenResponse response = service.acquireOwner(CARD_ID);

        assertNotNull(response.token());
        assertFalse(response.token().isBlank());
        assertTrue(response.expiresAt().isAfter(Instant.now()));

        //Controlliamo la sessione salvata
        ArgumentCaptor<FlashcardEditLease> captor =
                ArgumentCaptor.forClass(FlashcardEditLease.class);

        verify(leaseRepo).save(captor.capture());

        FlashcardEditLease saved = captor.getValue();

        assertSame(card, saved.getFlashcard());
        assertSame(owner, saved.getEditor());
        assertNull(saved.getShareEditor());

        //Nel database salviamo l'hash e non il token originale
        assertEquals(
                OpaqueTokenGenerator.hash(response.token()),
                saved.getTokenHash()
        );
    }


    @Test //Un utente non può ottenere la sessione di una flashcard altrui
    void acquireOwner_TestNotOwner() {

        bloccaCard();

        when(card.getUser()).thenReturn(owner);
        when(owner.getId()).thenReturn(OTHER_ID);

        assertThrows(
                FlashcardNotFoundException.class,
                () -> service.acquireOwner(CARD_ID)
        );

        verify(leaseRepo, never()).save(any());
    }


    @Test //Non creiamo una seconda sessione mentre una è attiva
    void acquireOwner_TestAlreadyActive() {

        bloccaCard();
        preparaOwner();

        when(card.getId()).thenReturn(CARD_ID);

        Instant now = Instant.now();

        FlashcardEditLease active = creaLease(
                now.minusSeconds(10),
                now.plusSeconds(60)
        );

        when(leaseRepo.findById(CARD_ID)).thenReturn(Optional.of(active));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.acquireOwner(CARD_ID)
        );

        assertEquals(409, ex.getStatusCode().value());

        verify(leaseRepo, never()).save(any());
    }


    @Test //Una sessione scaduta può essere sostituita
    void acquireOwner_TestExpiredLease() {

        bloccaCard();
        preparaOwner();

        when(card.getId()).thenReturn(CARD_ID);

        Instant now = Instant.now();

        FlashcardEditLease oldLease = new FlashcardEditLease(
                card,
                editorUser,
                null,
                OpaqueTokenGenerator.hash("vecchio-token"),
                now.minusSeconds(180),
                now.minusSeconds(60)
        );

        when(leaseRepo.findById(CARD_ID))
                .thenReturn(Optional.of(oldLease));

        LeaseTokenResponse response = service.acquireOwner(CARD_ID);

        assertSame(owner, oldLease.getEditor());

        assertEquals(
                OpaqueTokenGenerator.hash(response.token()),
                oldLease.getTokenHash()
        );

        assertTrue(oldLease.getExpiresAt().isAfter(now));

        //La sessione viene aggiornata senza crearne una seconda
        verify(leaseRepo, never()).save(any());
    }


    @Test //Un Editor può ottenere la sessione della flashcard condivisa
    void acquireGroup_TestEditorSuccess() {

        preparaGruppo();

        when(card.getUser()).thenReturn(owner);
        when(owner.getId()).thenReturn(OTHER_ID);

        when(share.getId()).thenReturn(SHARE_ID);
        when(member.getId()).thenReturn(MEMBER_ID);

        when(editorRepo.findByShare_IdAndMembership_Id(SHARE_ID, MEMBER_ID))
                .thenReturn(Optional.of(grant));

        when(member.getUser()).thenReturn(editorUser);
        when(card.getId()).thenReturn(CARD_ID);

        LeaseTokenResponse response =
                service.acquireGroup(GROUP_ID, CARD_ID);

        assertNotNull(response.token());

        ArgumentCaptor<FlashcardEditLease> captor =
                ArgumentCaptor.forClass(FlashcardEditLease.class);

        verify(leaseRepo).save(captor.capture());

        FlashcardEditLease saved = captor.getValue();

        assertSame(editorUser, saved.getEditor());
        assertSame(grant, saved.getShareEditor());
    }


    @Test //Un Viewer non può ottenere una sessione di modifica
    void acquireGroup_TestViewerDenied() {

        preparaGruppo();

        when(card.getUser()).thenReturn(owner);
        when(owner.getId()).thenReturn(OTHER_ID);

        when(share.getId()).thenReturn(SHARE_ID);
        when(member.getId()).thenReturn(MEMBER_ID);

        when(editorRepo.findByShare_IdAndMembership_Id(SHARE_ID, MEMBER_ID))
                .thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.acquireGroup(GROUP_ID, CARD_ID)
        );

        assertEquals(403, ex.getStatusCode().value());

        verify(leaseRepo, never()).save(any());
    }


    @Test //Il proprietario non ha bisogno del permesso Editor
    void acquireGroup_TestOwnerSuccess() {

        preparaGruppo();
        preparaOwner();

        when(member.getUser()).thenReturn(owner);
        when(card.getId()).thenReturn(CARD_ID);

        LeaseTokenResponse response =
                service.acquireGroup(GROUP_ID, CARD_ID);

        assertNotNull(response.token());

        ArgumentCaptor<FlashcardEditLease> captor =
                ArgumentCaptor.forClass(FlashcardEditLease.class);

        verify(leaseRepo).save(captor.capture());

        assertNull(captor.getValue().getShareEditor());

        verifyNoInteractions(editorRepo);
    }


    @Test //Rinnoviamo una sessione ancora valida
    void renew_TestSuccess() {

        bloccaCard();
        preparaOwner();

        Instant now = Instant.now();

        FlashcardEditLease lease = creaLease(
                now.minusSeconds(10),
                now.plusSeconds(30)
        );

        Instant oldExpiration = lease.getExpiresAt();

        when(leaseRepo.findById(CARD_ID)).thenReturn(Optional.of(lease));

        LeaseTokenResponse response = service.renew(CARD_ID, TOKEN);

        assertEquals(TOKEN, response.token());
        assertTrue(response.expiresAt().isAfter(oldExpiration));
        assertEquals(lease.getExpiresAt(), response.expiresAt());
    }


    @Test //Non rinnoviamo una sessione scaduta
    void renew_TestExpiredLease() {

        bloccaCard();
        preparaOwner();

        Instant now = Instant.now();

        FlashcardEditLease lease = creaLease(
                now.minusSeconds(180),
                now.minusSeconds(60)
        );

        when(leaseRepo.findById(CARD_ID)).thenReturn(Optional.of(lease));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.renew(CARD_ID, TOKEN)
        );

        assertEquals(409, ex.getStatusCode().value());
    }


    @Test //Non rinnoviamo una sessione con token sbagliato
    void renew_TestWrongToken() {

        bloccaCard();

        Instant now = Instant.now();

        FlashcardEditLease lease = creaLease(
                now.minusSeconds(10),
                now.plusSeconds(60)
        );

        when(leaseRepo.findById(CARD_ID)).thenReturn(Optional.of(lease));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.renew(CARD_ID, "token-sbagliato")
        );

        assertEquals(403, ex.getStatusCode().value());
    }


    @Test //Il proprietario libera la sessione di modifica
    void release_TestSuccess() {

        bloccaCard();
        preparaOwner();

        Instant now = Instant.now();

        FlashcardEditLease lease = creaLease(
                now.minusSeconds(10),
                now.plusSeconds(60)
        );

        when(leaseRepo.findById(CARD_ID)).thenReturn(Optional.of(lease));

        service.release(CARD_ID, TOKEN);

        verify(leaseRepo).delete(lease);
    }


    @Test //Un altro utente non può liberare la sessione
    void release_TestOtherUser() {

        bloccaCard();

        Instant now = Instant.now();

        FlashcardEditLease lease = creaLease(
                now.minusSeconds(10),
                now.plusSeconds(60)
        );

        when(leaseRepo.findById(CARD_ID)).thenReturn(Optional.of(lease));

        when(owner.getId()).thenReturn(OTHER_ID);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.release(CARD_ID, TOKEN)
        );

        assertEquals(403, ex.getStatusCode().value());

        verify(leaseRepo, never()).delete(any());
    }


    @Test //Una flashcard senza sessione risulta libera
    void getOwnerStatus_TestFree() {

        when(currentUser.getCurrentUserId()).thenReturn(USER_ID);

        when(cardRepo.findByIdAndUser_Id(CARD_ID, USER_ID)).thenReturn(Optional.of(card));

        FlashcardLeaseResponse response = service.getOwnerStatus(CARD_ID);

        assertEquals(CARD_ID, response.flashcardId());
        assertFalse(response.active());
        assertNull(response.editorUserId());
        assertNull(response.expiresAt());
    }


    @Test //Non mostriamo l'Editor se appartiene a un altro gruppo
    void getGroupStatus_TestHiddenEditor() {

        when(currentUser.getCurrentUserId()).thenReturn(USER_ID);

        when(groupRepo.findById(GROUP_ID)).thenReturn(Optional.of(group));

        when(memberRepo.existsByGroup_IdAndUser_Id(GROUP_ID, USER_ID)).thenReturn(true);

        when(shareRepo.findByFlashcard_IdAndGroup_Id(CARD_ID, GROUP_ID))
                .thenReturn(Optional.of(share));

        Instant now = Instant.now();

        FlashcardEditLease lease = new FlashcardEditLease(
                card,
                editorUser,
                grant,
                OpaqueTokenGenerator.hash(TOKEN),
                now.minusSeconds(10),
                now.plusSeconds(60)
        );

        when(leaseRepo.findById(CARD_ID)).thenReturn(Optional.of(lease));

        when(editorUser.getId()).thenReturn(OTHER_ID);

        FlashcardLeaseResponse response =
                service.getGroupStatus(GROUP_ID, CARD_ID);

        assertTrue(response.active());
        assertNull(response.editorUserId());

        assertEquals(lease.getAcquiredAt(), response.acquiredAt());
        assertEquals(lease.getExpiresAt(), response.expiresAt());
    }


    @Test //Un utente esterno non può vedere lo stato della sessione
    void getGroupStatus_TestNotMember() {

        when(currentUser.getCurrentUserId()).thenReturn(USER_ID);

        when(groupRepo.findById(GROUP_ID)).thenReturn(Optional.of(group));

        assertThrows(
                GroupAccessDeniedException.class,
                () -> service.getGroupStatus(GROUP_ID, CARD_ID)
        );

        verifyNoInteractions(shareRepo);
    }
}