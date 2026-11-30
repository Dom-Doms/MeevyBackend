
package it.domrita.meevy.checklist.service;
import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.checklist.dto.*;
import it.domrita.meevy.checklist.exception.*;
import it.domrita.meevy.checklist.model.*;
import it.domrita.meevy.checklist.repository.*;
import it.domrita.meevy.subject.exception.SubjectNotFoundException;
import it.domrita.meevy.subject.model.Subject;
import it.domrita.meevy.subject.repository.SubjectRepository;
import it.domrita.meevy.user.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChecklistServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long SUBJECT_ID = 10L;
    private static final Long CHECKLIST_ID = 20L;
    private static final Long ITEM_ID = 30L;

    @Mock
    private ChecklistRepository checklistRepository;

    @Mock
    private ChecklistItemRepository itemRepository;

    @Mock
    private SubjectRepository subjectRepository;

    @Mock
    private CurrentUserIdProvider currentUserIdProvider;

    @InjectMocks
    private ChecklistService service;

    private Subject subject;
    private Checklist checklist;
    private ChecklistItem item;

    @BeforeEach
    void setUp() {
        User user = new User(
                "test@example.com",
                "hash",
                "Mario",
                "Rossi"
        );
        ReflectionTestUtils.setField(user, "id", USER_ID);

        subject = new Subject("Informatica", user);
        ReflectionTestUtils.setField(subject, "id", SUBJECT_ID);

        checklist = new Checklist(subject);
        ReflectionTestUtils.setField(
                checklist, "id", CHECKLIST_ID
        );

        item = new ChecklistItem(checklist, "Studiare Java");
        ReflectionTestUtils.setField(item, "id", ITEM_ID);
    }

    // Simula l'accesso a una checklist dell'utente.
    private void allowChecklist() {
        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(USER_ID);

        when(checklistRepository.findByIdAndSubject_User_Id(
                CHECKLIST_ID, USER_ID
        )).thenReturn(Optional.of(checklist));
    }

    // Simula l'accesso a un'attività dell'utente.
    private void allowItem() {
        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(USER_ID);

        when(itemRepository.findByIdAndChecklist_Subject_User_Id(
                ITEM_ID, USER_ID
        )).thenReturn(Optional.of(item));
    }

    @Test
    void createsChecklist() {
        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(USER_ID);

        when(subjectRepository.findByIdAndUser_Id(
                SUBJECT_ID, USER_ID
        )).thenReturn(Optional.of(subject));

        when(checklistRepository.saveAndFlush(any(Checklist.class)))
                .thenAnswer(invocation -> {
                    Checklist saved = invocation.getArgument(0);
                    ReflectionTestUtils.setField(
                            saved, "id", CHECKLIST_ID
                    );
                    return saved;
                });

        ChecklistResponse response =
                service.createChecklist(
                        new ChecklistRequest(SUBJECT_ID)
                );

        assertEquals(CHECKLIST_ID, response.id());
        assertEquals(SUBJECT_ID, response.subjectId());

        verify(checklistRepository).saveAndFlush(
                any(Checklist.class)
        );
    }

    @Test
    void rejectsForeignSubject() {
        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(USER_ID);

        assertThrows(
                SubjectNotFoundException.class,
                () -> service.createChecklist(
                        new ChecklistRequest(SUBJECT_ID)
                )
        );

        verifyNoInteractions(checklistRepository);
    }

    @Test
    void getsChecklist() {
        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(USER_ID);

        when(subjectRepository.findByIdAndUser_Id(
                SUBJECT_ID, USER_ID
        )).thenReturn(Optional.of(subject));

        when(checklistRepository
                .findBySubject_IdAndSubject_User_Id(
                        SUBJECT_ID, USER_ID
                )).thenReturn(Optional.of(checklist));

        ChecklistResponse response =
                service.getChecklistBySubjectId(SUBJECT_ID);

        assertEquals(CHECKLIST_ID, response.id());
        assertEquals(SUBJECT_ID, response.subjectId());
    }

    @Test
    void createsItem() {
        allowChecklist();

        when(itemRepository.save(any(ChecklistItem.class)))
                .thenAnswer(invocation -> {
                    ChecklistItem saved = invocation.getArgument(0);
                    ReflectionTestUtils.setField(
                            saved, "id", ITEM_ID
                    );
                    return saved;
                });

        ChecklistItemResponse response =
                service.createChecklistItem(
                        CHECKLIST_ID,
                        new ChecklistItemRequest("  Ripassare SQL  ")
                );

        assertEquals(ITEM_ID, response.id());
        assertEquals(CHECKLIST_ID, response.checklistId());
        assertEquals("Ripassare SQL", response.text());
        assertFalse(response.completed());
    }

    @Test
    void listsItems() {
        allowChecklist();

        when(itemRepository
                .findAllByChecklist_IdAndChecklist_Subject_User_IdOrderByIdAsc(
                        CHECKLIST_ID, USER_ID
                )).thenReturn(List.of(item));

        List<ChecklistItemResponse> result =
                service.getChecklistItems(CHECKLIST_ID);

        assertEquals(1, result.size());
        assertEquals(ITEM_ID, result.getFirst().id());
        assertEquals("Studiare Java", result.getFirst().text());
    }

    @Test
    void updatesItem() {
        allowItem();

        when(itemRepository.save(item)).thenReturn(item);

        ChecklistItemResponse response =
                service.updateChecklistItem(
                        ITEM_ID,
                        new ChecklistItemRequest("  Studiare Spring  ")
                );

        assertEquals("Studiare Spring", response.text());
        assertEquals("Studiare Spring", item.getText());

        verify(itemRepository).save(item);
    }

    @Test
    void togglesCompleted() {
        allowItem();

        when(itemRepository.save(item)).thenReturn(item);

        ChecklistItemResponse completed =
                service.updateChecklistItemCompleted(
                        ITEM_ID,
                        new ChecklistItemCompletedRequest(true)
                );

        assertTrue(completed.completed());

        ChecklistItemResponse reopened =
                service.updateChecklistItemCompleted(
                        ITEM_ID,
                        new ChecklistItemCompletedRequest(false)
                );

        assertFalse(reopened.completed());
        verify(itemRepository, times(2)).save(item);
    }

    @Test
    void deletesItem() {
        allowItem();

        service.deleteChecklistItem(ITEM_ID);

        verify(itemRepository).delete(item);
    }

    @Test
    void rejectsForeignItem() {
        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(USER_ID);

        assertThrows(
                ChecklistItemNotFoundException.class,
                () -> service.updateChecklistItem(
                        ITEM_ID,
                        new ChecklistItemRequest("Test")
                )
        );

        verify(itemRepository, never())
                .save(any(ChecklistItem.class));
    }

    @Test
    void rejectsForeignChecklist() {
        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(USER_ID);

        assertThrows(
                ChecklistNotFoundException.class,
                () -> service.createChecklistItem(
                        CHECKLIST_ID,
                        new ChecklistItemRequest("Nuova attività")
                )
        );

        verifyNoInteractions(itemRepository);
    }
}
