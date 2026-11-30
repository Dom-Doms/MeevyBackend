
package it.domrita.meevy.resource.controller;

import it.domrita.meevy.common.exception.GlobalExceptionHandler;
import it.domrita.meevy.group.exception.GroupNotFoundException;
import it.domrita.meevy.resource.dto.*;
import it.domrita.meevy.resource.service.BatchUploadService;
import it.domrita.meevy.resource.service.ResourceService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class GroupResourceBatchControllerTest {

    @Mock
    private ResourceService resourceService;

    @Mock
    private BatchUploadService batchUploadService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new GroupResourceController(
                                resourceService,
                                batchUploadService
                        )
                )
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private MockMultipartFile file() {
        return new MockMultipartFile(
                "files",
                "gruppo.pdf",
                "application/pdf",
                new byte[]{1, 2, 3}
        );
    }

    @Test
    void uploadBatch_caricaFileNelGruppo()
            throws Exception {

        ResourceResponse resource = new ResourceResponse(
                15L,
                "gruppo.pdf",
                "application/pdf",
                3,
                null,
                Instant.parse("2026-11-30T12:00:00Z")
        );

        BatchUploadResponse response =
                new BatchUploadResponse(
                        1,
                        1,
                        0,
                        List.of(
                                new BatchFileResult(
                                        0,
                                        "gruppo.pdf",
                                        true,
                                        resource,
                                        null,
                                        null
                                )
                        )
                );

        when(batchUploadService.uploadGroup(
                eq(4L),
                any(MultipartFile[].class)
        )).thenReturn(response);

        mockMvc.perform(
                        multipart(
                                "/groups/4/resources/batch"
                        ).file(file())
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.uploaded").value(1))
                .andExpect(jsonPath("$.results[0].resource.id")
                        .value(15));

        verify(batchUploadService).uploadGroup(
                eq(4L),
                argThat(files -> files.length == 1)
        );

        verifyNoInteractions(resourceService);
    }

    @Test
    void uploadBatch_utenteNonAutorizzatoRestituisce404()
            throws Exception {

        when(batchUploadService.uploadGroup(
                eq(4L),
                any(MultipartFile[].class)
        )).thenThrow(new GroupNotFoundException(4L));

        mockMvc.perform(
                        multipart(
                                "/groups/4/resources/batch"
                        ).file(file())
                )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code")
                        .value("GROUP_NOT_FOUND"));
    }

    @Test
    void uploadBatch_senzaFileRestituisce400()
            throws Exception {

        mockMvc.perform(
                        multipart(
                                "/groups/4/resources/batch"
                        )
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(batchUploadService);
    }
}
