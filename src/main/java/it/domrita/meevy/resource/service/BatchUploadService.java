
package it.domrita.meevy.resource.service;

import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.group.exception.GroupNotFoundException;
import it.domrita.meevy.resource.dto.BatchFileResult;
import it.domrita.meevy.resource.dto.BatchUploadResponse;
import it.domrita.meevy.resource.dto.ResourceResponse;
import it.domrita.meevy.resource.exception.InvalidResourceException;
import it.domrita.meevy.resource.exception.ResourceStorageException;
import it.domrita.meevy.subject.exception.SubjectNotFoundException;

import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class BatchUploadService {

    private static final Logger log =
            LoggerFactory.getLogger(BatchUploadService.class);

    private static final int MAX_FILES = 5;
    private static final int WORKER_COUNT = 3;
    private static final int QUEUE_CAPACITY = 16;

    private final ResourceService resourceService;
    private final CurrentUserIdProvider currentUserIdProvider;
    private final ThreadPoolExecutor executor;

    public BatchUploadService(
            ResourceService resourceService,
            CurrentUserIdProvider currentUserIdProvider
    ) {
        this.resourceService = resourceService;
        this.currentUserIdProvider = currentUserIdProvider;

        AtomicInteger counter = new AtomicInteger();

        /*
         * Il thread della richiesta produce i task.
         * I worker li prelevano da una BlockingQueue condivisa.
         *
         * In caso di saturazione, il thread chiamante
         * esegue parte del lavoro: la coda resta limitata.
         */
        this.executor = new ThreadPoolExecutor(
                WORKER_COUNT,
                WORKER_COUNT,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(QUEUE_CAPACITY),
                task -> new Thread(
                        task,
                        "meevy-upload-" + counter.incrementAndGet()
                ),
                (task, pool) -> {
                    if (pool.isShutdown()) {
                        throw new RejectedExecutionException(
                                "Servizio di upload in arresto."
                        );
                    }
                    task.run();
                }
        );
    }

    public BatchUploadResponse uploadPersonal(
            MultipartFile[] files,
            Long subjectId
    ) {
        return execute(files, subjectId, null);
    }

    public BatchUploadResponse uploadGroup(
            Long groupId,
            MultipartFile[] files
    ) {
        if (groupId == null) {
            throw new IllegalArgumentException(
                    "L'ID del gruppo è obbligatorio."
            );
        }

        return execute(files, null, groupId);
    }

    private BatchUploadResponse execute(
            MultipartFile[] files,
            Long subjectId,
            Long groupId
    ) {
        validateFiles(files);

        // Leggiamo l'utente prima di entrare nei worker.
        Long userId = currentUserIdProvider.getCurrentUserId();

        // Le autorizzazioni generali si controllano prima del batch.
        resourceService.validateBatchDestination(
                userId, subjectId, groupId
        );

        List<Callable<BatchFileResult>> tasks =
                new ArrayList<>();

        for (int i = 0; i < files.length; i++) {
            final int index = i;
            final MultipartFile file = files[i];

            tasks.add(() -> uploadOne(
                    index, file, userId, subjectId, groupId
            ));
        }

        List<BatchFileResult> results = new ArrayList<>();

        try {
            /*
             * invokeAll aspetta il completamento di tutti i task
             * e restituisce i Future nell'ordine di inserimento.
             */
            List<Future<BatchFileResult>> futures =
                    executor.invokeAll(tasks);

            for (int i = 0; i < futures.size(); i++) {
                try {
                    results.add(futures.get(i).get());

                } catch (ExecutionException ex) {
                    log.error(
                            "Errore inatteso nel worker del file {}",
                            i,
                            ex.getCause()
                    );

                    results.add(failure(
                            i,
                            files[i],
                            "UPLOAD_ERROR",
                            "Impossibile completare il caricamento."
                    ));
                }
            }

        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();

            throw new IllegalStateException(
                    "Caricamento batch interrotto.",
                    ex
            );
        }

        int uploaded = (int) results.stream()
                .filter(BatchFileResult::uploaded)
                .count();

        return new BatchUploadResponse(
                files.length,
                uploaded,
                files.length - uploaded,
                List.copyOf(results)
        );
    }

    private BatchFileResult uploadOne(
            int index,
            MultipartFile file,
            Long userId,
            Long subjectId,
            Long groupId
    ) {
        try {
            ResourceResponse response = groupId == null
                    ? resourceService.uploadAsUser(
                    file, subjectId, userId
            )
                    : resourceService.uploadToGroupAsUser(
                    groupId, file, userId
            );

            return new BatchFileResult(
                    index,
                    response.originalFilename(),
                    true,
                    response,
                    null,
                    null
            );

        } catch (InvalidResourceException ex) {
            return failure(
                    index, file, "INVALID_RESOURCE", ex.getMessage()
            );

        } catch (ResourceStorageException ex) {
            return failure(
                    index, file, "RESOURCE_STORAGE_ERROR",
                    ex.getMessage()
            );

        } catch (SubjectNotFoundException ex) {
            return failure(
                    index, file, "SUBJECT_NOT_FOUND",
                    ex.getMessage()
            );

        } catch (GroupNotFoundException ex) {
            return failure(
                    index, file, "GROUP_NOT_FOUND",
                    ex.getMessage()
            );

        } catch (RuntimeException ex) {
            log.error(
                    "Errore inatteso durante l'upload del file {}",
                    index,
                    ex
            );

            return failure(
                    index,
                    file,
                    "UPLOAD_ERROR",
                    "Impossibile completare il caricamento."
            );
        }
    }

    private BatchFileResult failure(
            int index,
            MultipartFile file,
            String code,
            String message
    ) {
        return new BatchFileResult(
                index,
                file == null ? null : file.getOriginalFilename(),
                false,
                null,
                code,
                message
        );
    }

    private void validateFiles(MultipartFile[] files) {
        if (files == null || files.length == 0) {
            throw new InvalidResourceException(
                    "Devi selezionare almeno un file."
            );
        }

        if (files.length > MAX_FILES) {
            throw new InvalidResourceException(
                    "Puoi caricare al massimo "
                            + MAX_FILES + " file per volta."
            );
        }
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdown();

        try {
            if (!executor.awaitTermination(
                    30, TimeUnit.SECONDS
            )) {
                executor.shutdownNow();
            }

        } catch (InterruptedException ex) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
