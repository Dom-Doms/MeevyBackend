
package it.domrita.meevy.checklist.controller;
import it.domrita.meevy.checklist.dto.*;
import it.domrita.meevy.checklist.exception.ChecklistItemNotFoundException;
import it.domrita.meevy.checklist.service.ChecklistService;
import it.domrita.meevy.common.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.util.List;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ChecklistController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class ChecklistControllerTest {

    private static final String BASE = "/checklists";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ChecklistService service;

    private ChecklistItemResponse item(
            Long id, String text, boolean completed
    ) {
        return new ChecklistItemResponse(
                id, 20L, text, completed
        );
    }

    @Test
    void createsChecklist() throws Exception {
        when(service.createChecklist(new ChecklistRequest(10L)))
                .thenReturn(new ChecklistResponse(20L, 10L));

        mvc.perform(post(BASE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subjectId\":10}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(20))
                .andExpect(jsonPath("$.subjectId").value(10));
    }

    @Test
    void getsChecklist() throws Exception {
        when(service.getChecklistBySubjectId(10L))
                .thenReturn(new ChecklistResponse(20L, 10L));

        mvc.perform(get(BASE + "/subject/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(20));
    }

    @Test
    void createsItem() throws Exception {
        when(service.createChecklistItem(
                eq(20L), any(ChecklistItemRequest.class)
        )).thenReturn(item(30L, "Studiare Java", false));

        mvc.perform(post(BASE + "/20/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Studiare Java\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(30))
                .andExpect(jsonPath("$.text").value("Studiare Java"))
                .andExpect(jsonPath("$.completed").value(false));
    }

    @Test
    void listsItems() throws Exception {
        when(service.getChecklistItems(20L))
                .thenReturn(List.of(
                        item(30L, "Java", false),
                        item(31L, "SQL", true)
                ));

        mvc.perform(get(BASE + "/20/items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].text").value("Java"))
                .andExpect(jsonPath("$[1].completed").value(true));
    }

    @Test
    void updatesItem() throws Exception {
        when(service.updateChecklistItem(
                eq(30L), any(ChecklistItemRequest.class)
        )).thenReturn(item(30L, "Spring Boot", false));

        mvc.perform(put(BASE + "/items/30")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Spring Boot\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("Spring Boot"));
    }

    @Test
    void completesItem() throws Exception {
        when(service.updateChecklistItemCompleted(
                eq(30L), any(ChecklistItemCompletedRequest.class)
        )).thenReturn(item(30L, "Java", true));

        mvc.perform(patch(BASE + "/items/30/completed")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"completed\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true));
    }

    @Test
    void deletesItem() throws Exception {
        mvc.perform(delete(BASE + "/items/30"))
                .andExpect(status().isNoContent());

        verify(service).deleteChecklistItem(30L);
    }

    @Test
    void rejectsBlankText() throws Exception {
        mvc.perform(post(BASE + "/20/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields.text").exists());

        verifyNoInteractions(service);
    }

    @Test
    void rejectsNullCompleted() throws Exception {
        mvc.perform(patch(BASE + "/items/30/completed")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"completed\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields.completed").exists());

        verifyNoInteractions(service);
    }

    @Test
    void rejectsMissingItem() throws Exception {
        when(service.updateChecklistItem(
                eq(30L), any(ChecklistItemRequest.class)
        )).thenThrow(new ChecklistItemNotFoundException(30L));

        mvc.perform(put(BASE + "/items/30")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Java\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code")
                        .value("CHECKLIST_ITEM_NOT_FOUND"));
    }
}
