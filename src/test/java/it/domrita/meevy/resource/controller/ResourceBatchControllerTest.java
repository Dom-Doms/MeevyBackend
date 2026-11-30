
package it.domrita.meevy.resource.controller;

import it.domrita.meevy.common.exception.GlobalExceptionHandler;
import it.domrita.meevy.resource.dto.*;
import it.domrita.meevy.resource.exception.InvalidResourceException;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class ResourceBatchControllerTest {

    @Mock
    private ResourceService resourceService;

    @Mock
    private BatchUploadService batchUploadService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new ResourceController(
                                resourceService,
                                batchUploadService
                        )
                )
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private MockMultipartFile file(String filename) {
        return new MockMultipartFile(
                "files",
                filename,
                "application/pdf",
                new byte[]{1, 2, 3}
        );
    }

    private ResourceResponse resource() {
        return new ResourceResponse(
                10L,
                "appunti.pdf",
                "application/pdf",
                3,
                7L,
                Instant.parse("2026-11-30T12:00:00Z")
        );
    }

    @Test
    void uploadBatch_restituisceRisultati() throws Exception {

        BatchUploadResponse response =
                new BatchUploadResponse(
                        2,
                        2,
                        0,
                        List.of(
                                new BatchFileResult(
                                        0, "appunti.pdf", true,
                                        resource(), null, null
                                ),
                                new BatchFileResult(
                                        1, "altro.pdf", true,
                                        resource(), null, null
                                )
                        )
                );

        when(batchUploadService.uploadPersonal(
                any(MultipartFile[].class),
                eq(7L)
        )).thenReturn(response);

        mockMvc.perform(
                        multipart("/resources/batch")
                                .file(file("appunti.pdf"))
                                .file(file("altro.pdf"))
                                .param("subjectId", "7")
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.uploaded").value(2))
                .andExpect(jsonPath("$.failed").value(0))
                .andExpect(jsonPath("$.results[0].uploaded")
                        .value(true))
                .andExpect(jsonPath("$.results[1].filename")
                        .value("altro.pdf"));

        verify(batchUploadService).uploadPersonal(
                argThat(files -> files.length == 2),
                eq(7L)
        );

        verifyNoInteractions(resourceService);
    }

    @Test
    void uploadBatch_restituisceSuccessoParziale()
            throws Exception {

        BatchUploadResponse response =
                new BatchUploadResponse(
                        2,
                        1,
                        1,
                        List.of(
                                new BatchFileResult(
                                        0, "appunti.pdf", true,
                                        resource(), null, null
                                ),
                                new BatchFileResult(
                                        1, "errore.pdf", false,
                                        null,
                                        "INVALID_RESOURCE",
                                        "File non valido."
                                )
                        )
                );

        when(batchUploadService.uploadPersonal(
                any(MultipartFile[].class),
                isNull()
        )).thenReturn(response);

        mockMvc.perform(
                        multipart("/resources/batch")
                                .file(file("appunti.pdf"))
                                .file(file("errore.pdf"))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uploaded").value(1))
                .andExpect(jsonPath("$.failed").value(1))
                .andExpect(jsonPath("$.results[1].uploaded")
                        .value(false))
                .andExpect(jsonPath("$.results[1].errorCode")
                        .value("INVALID_RESOURCE"));
    }

    @Test
    void uploadBatch_senzaFileRestituisce400()
            throws Exception {

        mockMvc.perform(
                        multipart("/resources/batch")
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(batchUploadService);
    }

    @Test
    void uploadBatch_batchNonValidoRestituisce400()
            throws Exception {

        when(batchUploadService.uploadPersonal(
                any(MultipartFile[].class),
                isNull()
        )).thenThrow(
                new InvalidResourceException(
                        "Troppi file."
                )
        );

        mockMvc.perform(
                        multipart("/resources/batch")
                                .file(file("appunti.pdf"))
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_RESOURCE"));
    }
}
