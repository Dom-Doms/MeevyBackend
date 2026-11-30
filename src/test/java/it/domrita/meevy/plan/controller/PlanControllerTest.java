
package it.domrita.meevy.plan.controller;

import it.domrita.meevy.common.exception.GlobalExceptionHandler;
import it.domrita.meevy.plan.dto.*;
import it.domrita.meevy.plan.exception.*;
import it.domrita.meevy.plan.service.PlanService;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PlanController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class PlanControllerTest {

    private static final String BASE = "/groups/10/plan";

    private static final Instant NOW =
            Instant.parse("2026-11-30T12:00:00Z");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PlanService service;

    @Test
    void createsPlan() throws Exception {
        when(service.create(eq(10L), any()))
                .thenReturn(plan());

        mvc.perform(post(BASE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Preparazione SQL"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(20))
                .andExpect(jsonPath("$.title").value("Preparazione SQL"));

        verify(service).create(eq(10L), any());
    }

    @Test
    void getsPlan() throws Exception {
        when(service.get(10L)).thenReturn(plan());

        mvc.perform(get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.groupId").value(10))
                .andExpect(jsonPath("$.createdByUserId").value(1));
    }

    @Test
    void updatesPlan() throws Exception {
        when(service.update(eq(10L), any()))
                .thenReturn(plan());

        mvc.perform(put(BASE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Preparazione SQL"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Preparazione SQL"));
    }

    @Test
    void deletesPlan() throws Exception {
        mvc.perform(delete(BASE))
                .andExpect(status().isNoContent());

        verify(service).delete(10L);
    }

    @Test
    void addsItem() throws Exception {
        when(service.addItem(eq(10L), any()))
                .thenReturn(item());

        mvc.perform(post(BASE + "/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "text":"Capitolo 1",
                                  "dueDate":"2026-12-15"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(30))
                .andExpect(jsonPath("$.text").value("Capitolo 1"))
                .andExpect(jsonPath("$.completed").value(false));
    }

    @Test
    void getsItems() throws Exception {
        when(service.getItems(10L))
                .thenReturn(List.of(item()));

        mvc.perform(get(BASE + "/items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(30))
                .andExpect(jsonPath("$[0].text").value("Capitolo 1"));
    }

    @Test
    void updatesItem() throws Exception {
        when(service.updateItem(eq(10L), eq(30L), any()))
                .thenReturn(item());

        mvc.perform(put(BASE + "/items/30")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "text":"Capitolo 1",
                                  "dueDate":"2026-12-15"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(30));
    }

    @Test
    void completesItem() throws Exception {
        ItemResponse completed = new ItemResponse(
                30L, 20L, 1L,
                "Capitolo 1",
                LocalDate.of(2026, 12, 15),
                true,
                NOW,
                NOW
        );

        when(service.completeItem(eq(10L), eq(30L), any()))
                .thenReturn(completed);

        mvc.perform(patch(BASE + "/items/30/completed")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"completed":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true));
    }

    @Test
    void deletesItem() throws Exception {
        mvc.perform(delete(BASE + "/items/30"))
                .andExpect(status().isNoContent());

        verify(service).deleteItem(10L, 30L);
    }

    @Test
    void rejectsBlankTitle() throws Exception {
        mvc.perform(post(BASE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":" "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields.title").exists());

        verifyNoInteractions(service);
    }

    @Test
    void rejectsLongTitle() throws Exception {
        String json = "{\"title\":\"" + "a".repeat(151) + "\"}";

        mvc.perform(post(BASE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void rejectsBlankItem() throws Exception {
        mvc.perform(post(BASE + "/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"text":" ","dueDate":null}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.text").exists());

        verifyNoInteractions(service);
    }

    @Test
    void rejectsMissingCompleted() throws Exception {
        mvc.perform(patch(BASE + "/items/30/completed")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.completed").exists());

        verifyNoInteractions(service);
    }

    @Test
    void rejectsInvalidDate() throws Exception {
        mvc.perform(post(BASE + "/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "text":"Capitolo 1",
                                  "dueDate":"data-non-valida"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_JSON"));

        verifyNoInteractions(service);
    }

    @Test
    void returnsPlan404() throws Exception {
        when(service.get(10L))
                .thenThrow(new PlanNotFoundException(10L));

        mvc.perform(get(BASE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLAN_NOT_FOUND"));
    }

    @Test
    void returnsItem404() throws Exception {
        when(service.updateItem(eq(10L), eq(99L), any()))
                .thenThrow(new PlanItemNotFoundException(99L));

        mvc.perform(put(BASE + "/items/99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "text":"Capitolo 1",
                                  "dueDate":null
                                }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLAN_ITEM_NOT_FOUND"));
    }

    private PlanResponse plan() {
        return new PlanResponse(
                20L,
                10L,
                1L,
                "Preparazione SQL",
                NOW,
                NOW
        );
    }

    private ItemResponse item() {
        return new ItemResponse(
                30L,
                20L,
                1L,
                "Capitolo 1",
                LocalDate.of(2026, 12, 15),
                false,
                NOW,
                NOW
        );
    }
}
