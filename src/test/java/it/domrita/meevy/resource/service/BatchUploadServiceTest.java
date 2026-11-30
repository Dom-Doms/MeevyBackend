
package it.domrita.meevy.resource.service;

import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.group.exception.GroupNotFoundException;
import it.domrita.meevy.resource.dto.BatchUploadResponse;
import it.domrita.meevy.resource.dto.ResourceResponse;
import it.domrita.meevy.resource.exception.InvalidResourceException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BatchUploadServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long SUBJECT_ID = 7L;
    private static final Long GROUP_ID = 4L;

    @Mock
    private ResourceService resourceService;

    @Mock
    private CurrentUserIdProvider currentUserIdProvider;

    private BatchUploadService batchUploadService;

    @BeforeEach
    void setUp() {
        batchUploadService = new BatchUploadService(
                resourceService,
                currentUserIdProvider
        );
    }

    @AfterEach
    void tearDown() {
        batchUploadService.shutdown();
    }

    private MockMultipartFile file(String filename) {
        return new MockMultipartFile(
                "files",
                filename,
                "application/pdf",
                new byte[]{1, 2, 3}
        );
    }

    private ResourceResponse response(
            Long id,
            String filename
    ) {
        return new ResourceResponse(
                id,
                filename,
                "application/pdf",
                3,
                null,
                Instant.parse("2026-11-30T12:00:00Z")
        );
    }

    private void authenticated() {
        when(currentUserIdProvider.getCurrentUserId())
                .thenReturn(USER_ID);
    }

    @Test
    void uploadPersonal_caricaTuttiIFile() {
        authenticated();

        when(resourceService.uploadAsUser(
                any(MultipartFile.class),
                eq(SUBJECT_ID),
                eq(USER_ID)
        )).thenAnswer(invocation -> {
            MultipartFile uploaded = invocation.getArgument(0);

            return response(
                    10L,
                    uploaded.getOriginalFilename()
            );
        });

        MultipartFile[] files = {
                file("primo.pdf"),
                file("secondo.pdf")
        };

        BatchUploadResponse result =
                batchUploadService.uploadPersonal(
                        files, SUBJECT_ID
                );

        assertEquals(2, result.total());
        assertEquals(2, result.uploaded());
        assertEquals(0, result.failed());

        assertEquals(2, result.results().size());
        assertTrue(result.results().get(0).uploaded());
        assertTrue(result.results().get(1).uploaded());

        assertEquals(
                "primo.pdf",
                result.results().get(0).filename()
        );

        assertEquals(
                "secondo.pdf",
                result.results().get(1).filename()
        );

        verify(resourceService).validateBatchDestination(
                USER_ID, SUBJECT_ID, null
        );

        verify(resourceService, times(2))
                .uploadAsUser(
                        any(MultipartFile.class),
                        eq(SUBJECT_ID),
                        eq(USER_ID)
                );

        // L'identità è acquisita una volta sul thread HTTP.
        verify(currentUserIdProvider, times(1))
                .getCurrentUserId();
    }

    @Test
    void uploadGroup_caricaNelGruppoCorretto() {
        authenticated();

        when(resourceService.uploadToGroupAsUser(
                eq(GROUP_ID),
                any(MultipartFile.class),
                eq(USER_ID)
        )).thenReturn(response(20L, "gruppo.pdf"));

        BatchUploadResponse result =
                batchUploadService.uploadGroup(
                        GROUP_ID,
                        new MultipartFile[]{file("gruppo.pdf")}
                );

        assertEquals(1, result.uploaded());
        assertEquals(0, result.failed());

        verify(resourceService).validateBatchDestination(
                USER_ID, null, GROUP_ID
        );

        verify(resourceService).uploadToGroupAsUser(
                eq(GROUP_ID),
                any(MultipartFile.class),
                eq(USER_ID)
        );

        verify(resourceService, never())
                .uploadAsUser(
                        any(),
                        any(),
                        any()
                );
    }

    @Test
    void uploadPersonal_erroreSingoloNonAnnullaGliAltri() {
        authenticated();

        when(resourceService.uploadAsUser(
                any(MultipartFile.class),
                isNull(),
                eq(USER_ID)
        )).thenAnswer(invocation -> {
            MultipartFile current = invocation.getArgument(0);

            if ("errore.pdf".equals(
                    current.getOriginalFilename()
            )) {
                throw new InvalidResourceException(
                        "File non valido."
                );
            }

            return response(
                    30L,
                    current.getOriginalFilename()
            );
        });

        MultipartFile[] files = {
                file("primo.pdf"),
                file("errore.pdf"),
                file("terzo.pdf")
        };

        BatchUploadResponse result =
                batchUploadService.uploadPersonal(files, null);

        assertEquals(3, result.total());
        assertEquals(2, result.uploaded());
        assertEquals(1, result.failed());

        assertTrue(result.results().get(0).uploaded());
        assertFalse(result.results().get(1).uploaded());
        assertTrue(result.results().get(2).uploaded());

        assertEquals(
                "INVALID_RESOURCE",
                result.results().get(1).errorCode()
        );

        assertNull(result.results().get(1).resource());
        assertEquals("File non valido.",
                result.results().get(1).message());

        verify(resourceService, times(3))
                .uploadAsUser(
                        any(MultipartFile.class),
                        isNull(),
                        eq(USER_ID)
                );
    }

    @Test
    void uploadPersonal_rifiutaBatchVuoto() {
        assertThrows(
                InvalidResourceException.class,
                () -> batchUploadService.uploadPersonal(
                        new MultipartFile[0],
                        null
                )
        );

        assertThrows(
                InvalidResourceException.class,
                () -> batchUploadService.uploadPersonal(
                        null,
                        null
                )
        );

        verifyNoInteractions(
                resourceService,
                currentUserIdProvider
        );
    }

    @Test
    void uploadPersonal_rifiutaPiuDiCinqueFile() {
        MultipartFile[] files = new MultipartFile[6];

        for (int i = 0; i < files.length; i++) {
            files[i] = file("file-" + i + ".pdf");
        }

        assertThrows(
                InvalidResourceException.class,
                () -> batchUploadService.uploadPersonal(
                        files, null
                )
        );

        verifyNoInteractions(
                resourceService,
                currentUserIdProvider
        );
    }

    @Test
    void uploadGroup_rifiutaGruppoNullo() {
        assertThrows(
                IllegalArgumentException.class,
                () -> batchUploadService.uploadGroup(
                        null,
                        new MultipartFile[]{file("test.pdf")}
                )
        );

        verifyNoInteractions(resourceService);
    }

    @Test
    void uploadGroup_utenteNonAutorizzatoNonAvviaWorker() {
        authenticated();

        doThrow(new GroupNotFoundException(GROUP_ID))
                .when(resourceService)
                .validateBatchDestination(
                        USER_ID, null, GROUP_ID
                );

        assertThrows(
                GroupNotFoundException.class,
                () -> batchUploadService.uploadGroup(
                        GROUP_ID,
                        new MultipartFile[]{file("test.pdf")}
                )
        );

        verify(resourceService, never())
                .uploadToGroupAsUser(
                        any(),
                        any(),
                        any()
                );
    }

    /*
     * TEST DELLA CONCORRENZA
     *
     * I tre worker devono iniziare l'elaborazione
     * prima che uno qualsiasi possa terminarla.
     *
     * Se i file fossero elaborati sequenzialmente,
     * il latch non raggiungerebbe mai zero in tempo.
     */
    @Test
    @Timeout(15)
    void uploadPersonal_treWorkerEseguonoContemporaneamente()
            throws Exception {

        authenticated();

        CountDownLatch started = new CountDownLatch(3);
        CountDownLatch release = new CountDownLatch(1);

        Set<String> threadNames =
                ConcurrentHashMap.newKeySet();

        when(resourceService.uploadAsUser(
                any(MultipartFile.class),
                isNull(),
                eq(USER_ID)
        )).thenAnswer(invocation -> {

            threadNames.add(Thread.currentThread().getName());

            started.countDown();

            if (!release.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException(
                        "Timeout nel test concorrente."
                );
            }

            MultipartFile current = invocation.getArgument(0);

            return response(
                    40L,
                    current.getOriginalFilename()
            );
        });

        ExecutorService requestExecutor =
                Executors.newSingleThreadExecutor();

        try {
            Future<BatchUploadResponse> future =
                    requestExecutor.submit(
                            () -> batchUploadService.uploadPersonal(
                                    new MultipartFile[]{
                                            file("a.pdf"),
                                            file("b.pdf"),
                                            file("c.pdf")
                                    },
                                    null
                            )
                    );

            // Tutti e tre devono essere attivi insieme.
            assertTrue(
                    started.await(3, TimeUnit.SECONDS),
                    "Non sono partiti tre worker concorrenti."
            );

            assertEquals(3, threadNames.size());

            assertTrue(threadNames.stream()
                    .allMatch(name ->
                            name.startsWith("meevy-upload-")
                    ));

            release.countDown();

            BatchUploadResponse result =
                    future.get(5, TimeUnit.SECONDS);

            assertEquals(3, result.uploaded());
            assertEquals(0, result.failed());

        } finally {
            release.countDown();
            requestExecutor.shutdownNow();
        }
    }

    @Test
    @Timeout(15)
    void uploadPersonal_mantieneOrdineOriginale()
            throws Exception {

        authenticated();

        CountDownLatch secondFinished =
                new CountDownLatch(1);

        when(resourceService.uploadAsUser(
                any(MultipartFile.class),
                isNull(),
                eq(USER_ID)
        )).thenAnswer(invocation -> {

            MultipartFile current = invocation.getArgument(0);
            String name = current.getOriginalFilename();

            if ("primo.pdf".equals(name)) {
                if (!secondFinished.await(
                        5, TimeUnit.SECONDS
                )) {
                    throw new IllegalStateException(
                            "Secondo file non completato."
                    );
                }
            } else {
                secondFinished.countDown();
            }

            return response(50L, name);
        });

        BatchUploadResponse result =
                batchUploadService.uploadPersonal(
                        new MultipartFile[]{
                                file("primo.pdf"),
                                file("secondo.pdf")
                        },
                        null
                );

        assertEquals(2, result.uploaded());

        assertEquals(
                "primo.pdf",
                result.results().get(0).filename()
        );

        assertEquals(
                "secondo.pdf",
                result.results().get(1).filename()
        );
    }

    /*
     * SATURAZIONE DELLA CODA
     *
     * Avviamo sei richieste simultanee da cinque file.
     * I worker iniziali sono occupati e la coda è limitata:
     * il meccanismo CallerRunsPolicy deve esercitare
     * la contropressione prevista dal servizio.
     */
    @Test
    @Timeout(20)
    void uploadPersonal_codaSaturaNonPerdeTask()
            throws Exception {

        authenticated();

        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch callerRan = new CountDownLatch(1);

        when(resourceService.uploadAsUser(
                any(MultipartFile.class),
                isNull(),
                eq(USER_ID)
        )).thenAnswer(invocation -> {

            if (!Thread.currentThread().getName()
                    .startsWith("meevy-upload-")) {
                callerRan.countDown();
            }

            if (!release.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException(
                        "Timeout durante la saturazione."
                );
            }

            MultipartFile current = invocation.getArgument(0);

            return response(
                    60L,
                    current.getOriginalFilename()
            );
        });

        ExecutorService callers =
                Executors.newFixedThreadPool(6);

        CountDownLatch ready = new CountDownLatch(6);
        CountDownLatch start = new CountDownLatch(1);

        List<Future<BatchUploadResponse>> futures =
                new ArrayList<>();

        try {
            for (int batch = 0; batch < 6; batch++) {

                futures.add(callers.submit(() -> {
                    ready.countDown();
                    start.await();

                    MultipartFile[] files = new MultipartFile[5];

                    for (int i = 0; i < files.length; i++) {
                        files[i] = file("file-" + i + ".pdf");
                    }

                    return batchUploadService.uploadPersonal(
                            files, null
                    );
                }));
            }

            assertTrue(
                    ready.await(3, TimeUnit.SECONDS)
            );

            start.countDown();

            // Verifica che la saturazione coinvolga il chiamante.
            assertTrue(
                    callerRan.await(5, TimeUnit.SECONDS),
                    "Non è stata esercitata la gestione della coda satura."
            );

            release.countDown();

            for (Future<BatchUploadResponse> future : futures) {
                BatchUploadResponse result =
                        future.get(8, TimeUnit.SECONDS);

                assertEquals(5, result.total());
                assertEquals(5, result.uploaded());
                assertEquals(0, result.failed());
            }

            verify(resourceService, times(30))
                    .uploadAsUser(
                            any(MultipartFile.class),
                            isNull(),
                            eq(USER_ID)
                    );

        } finally {
            start.countDown();
            release.countDown();
            callers.shutdownNow();
        }
    }

    @Test
    @Timeout(15)
    void uploadPersonal_interruzioneRipristinaFlag()
            throws Exception {

        authenticated();

        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        when(resourceService.uploadAsUser(
                any(MultipartFile.class),
                isNull(),
                eq(USER_ID)
        )).thenAnswer(invocation -> {
            started.countDown();
            release.await(5, TimeUnit.SECONDS);

            return response(70L, "test.pdf");
        });

        AtomicReference<Throwable> failure =
                new AtomicReference<>();

        AtomicBoolean interruptRestored =
                new AtomicBoolean(false);

        Thread caller = new Thread(() -> {
            try {
                batchUploadService.uploadPersonal(
                        new MultipartFile[]{file("test.pdf")},
                        null
                );

            } catch (Throwable ex) {
                failure.set(ex);
                interruptRestored.set(
                        Thread.currentThread().isInterrupted()
                );
            }
        });

        try {
            caller.start();

            assertTrue(
                    started.await(3, TimeUnit.SECONDS)
            );

            caller.interrupt();
            caller.join(3000);

            assertFalse(caller.isAlive());
            assertInstanceOf(
                    IllegalStateException.class,
                    failure.get()
            );
            assertTrue(interruptRestored.get());

        } finally {
            release.countDown();
            caller.interrupt();
            caller.join(3000);
        }
    }
}
