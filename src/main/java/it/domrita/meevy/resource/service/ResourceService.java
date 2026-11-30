
package it.domrita.meevy.resource.service;

import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.resource.dto.ResourceDownload;
import it.domrita.meevy.resource.dto.ResourceResponse;
import it.domrita.meevy.resource.exception.InvalidResourceException;
import it.domrita.meevy.resource.exception.ResourceNotFoundException;
import it.domrita.meevy.resource.exception.ResourceStorageException;
import it.domrita.meevy.resource.model.FileResource;
import it.domrita.meevy.resource.repository.FileResourceRepository;
import it.domrita.meevy.subject.exception.SubjectNotFoundException;
import it.domrita.meevy.subject.model.Subject;
import it.domrita.meevy.subject.repository.SubjectRepository;
import it.domrita.meevy.user.model.User;
import it.domrita.meevy.user.repository.UserRepository;

import it.domrita.meevy.group.exception.GroupAccessDeniedException;
import it.domrita.meevy.group.exception.GroupNotFoundException;
import it.domrita.meevy.group.model.GroupMembership;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.group.repository.GroupMembershipRepository;
import it.domrita.meevy.group.repository.StudyGroupRepository;
import it.domrita.meevy.group.role.GroupRole;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

@Service
public class ResourceService {

    private final FileResourceRepository resourceRepository;
    private final UserRepository userRepository;
    private final SubjectRepository subjectRepository;
    private final CurrentUserIdProvider currentUserIdProvider;
    private final LocalFileStorageService storageService;
    private final TransactionTemplate transactionTemplate;
    private static final Logger log =
            LoggerFactory.getLogger(ResourceService.class);

    private final StudyGroupRepository studyGroupRepository;
    private final GroupMembershipRepository groupMembershipRepository;

    public ResourceService(
            FileResourceRepository resourceRepository,
            UserRepository userRepository,
            SubjectRepository subjectRepository,
            CurrentUserIdProvider currentUserIdProvider,
            LocalFileStorageService storageService,
            PlatformTransactionManager transactionManager,
            StudyGroupRepository studyGroupRepository,
            GroupMembershipRepository groupMembershipRepository
    ) {
        this.resourceRepository = resourceRepository;
        this.userRepository = userRepository;
        this.subjectRepository = subjectRepository;
        this.currentUserIdProvider = currentUserIdProvider;
        this.storageService = storageService;

        this.studyGroupRepository = studyGroupRepository;
        this.groupMembershipRepository = groupMembershipRepository;

        this.transactionTemplate =
                new TransactionTemplate(transactionManager);
    }



    // Carica un documento personale.
    public ResourceResponse upload(
            MultipartFile file,
            Long subjectId
    ) {
        return uploadResource(file, subjectId, null);
    }

    // Carica un documento direttamente in un gruppo.
    public ResourceResponse uploadToGroup(
            Long groupId,
            MultipartFile file
    ) {
        if (groupId == null) {
            throw new IllegalArgumentException(
                    "L'ID del gruppo è obbligatorio."
            );
        }

        return uploadResource(file, null, groupId);
    }


    // Utilizzato dai worker del batch: l'identità dell'utente
// è stata acquisita sul thread autenticato della richiesta.
    ResourceResponse uploadAsUser(
            MultipartFile file,
            Long subjectId,
            Long userId
    ) {
        if (userId == null) {
            throw new IllegalArgumentException("Utente obbligatorio.");
        }

        return uploadResource(file, subjectId, null, userId);
    }

    ResourceResponse uploadToGroupAsUser(
            Long groupId,
            MultipartFile file,
            Long userId
    ) {
        if (groupId == null || userId == null) {
            throw new IllegalArgumentException(
                    "Gruppo e utente sono obbligatori."
            );
        }

        return uploadResource(file, null, groupId, userId);
    }

    // Verifica la destinazione prima di accodare i file.
    void validateBatchDestination(
            Long userId,
            Long subjectId,
            Long groupId
    ) {
        if (userId == null) {
            throw new IllegalArgumentException("Utente obbligatorio.");
        }

        if (groupId == null) {
            findOwnedSubject(subjectId, userId);
        } else {
            requireMembership(groupId, userId);
        }
    }



    /*
     * Gestisce il salvataggio sia dei file personali
     * sia dei documenti appartenenti ai gruppi.
     *
     * Un file personale può avere una materia.
     * Un file del gruppo appartiene invece al gruppo stesso.
     */

    private ResourceResponse uploadResource(
            MultipartFile file,
            Long subjectId,
            Long groupId
    ) {
        return uploadResource(file, subjectId, groupId, null);
    }

    private ResourceResponse uploadResource(
            MultipartFile file,
            Long subjectId,
            Long groupId,
            Long authenticatedUserId
    ) {
        if (file == null || file.isEmpty()) {
            throw new InvalidResourceException(
                    "Il file non può essere vuoto."
            );
        }

        String filename = cleanFilename(file.getOriginalFilename());


        Long userId = authenticatedUserId != null
                ? authenticatedUserId
                : currentUserIdProvider.getCurrentUserId();


        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException(
                        "Utente non presente nel database."
                ));

        Subject subject = null;

        if (groupId == null) {
            // I documenti personali possono appartenere a una materia.
            subject = findOwnedSubject(subjectId, userId);
        } else {
            // Controlliamo i permessi prima di scrivere sul disco.
            requireMembership(groupId, userId);
        }

        String contentType = file.getContentType();

        if (contentType == null || contentType.isBlank()
                || contentType.length() > 120) {
            contentType = MediaType.APPLICATION_OCTET_STREAM_VALUE;
        }

        final String validatedContentType = contentType;
        final Subject validatedSubject = subject;

        String storageKey;

        try {
            // Lo storage fisico è identico nei due casi.
            storageKey = storageService.save(file.getInputStream());
        } catch (IOException | UncheckedIOException ex) {
            throw new ResourceStorageException(
                    "Errore durante il salvataggio del documento.",
                    ex
            );
        }

        try {
            return transactionTemplate.execute(status -> {

                FileResource resource;

                if (groupId == null) {

                    resource = new FileResource(
                            user,
                            user,
                            validatedSubject,
                            filename,
                            storageKey,
                            validatedContentType,
                            file.getSize()
                    );

                } else {

                    /*
                     * Blocchiamo il gruppo e controlliamo nuovamente
                     * l'appartenenza prima del salvataggio nel database.
                     *
                     * Se nel frattempo il membro è stato rimosso,
                     * il caricamento viene annullato.
                     */
                    StudyGroup group = studyGroupRepository
                            .findByIdForUpdate(groupId)
                            .orElseThrow(() ->
                                    new GroupNotFoundException(groupId)
                            );

                    requireMembership(groupId, userId);

                    resource = new FileResource(
                            group,
                            user,
                            filename,
                            storageKey,
                            validatedContentType,
                            file.getSize()
                    );
                }

                FileResource saved =
                        resourceRepository.saveAndFlush(resource);

                return toResponse(saved);
            });

        } catch (RuntimeException ex) {

            /*
             * Il documento è già stato scritto sul disco.
             * Se il database fallisce, tentiamo di rimuoverlo
             * per evitare di lasciare un file orfano.
             */
            try {
                storageService.delete(storageKey);
            } catch (RuntimeException cleanupEx) {
                ex.addSuppressed(cleanupEx);
            }

            throw ex;
        }
    }

    // Recupera i propri file, eventualmente filtrati per materia
    @Transactional(readOnly = true)
    public List<ResourceResponse> getAll(Long subjectId) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        List<FileResource> resources;

        if (subjectId == null) {
            resources = resourceRepository
                    .findAllByOwnerUser_IdOrderByCreatedAtDesc(userId);
        } else {

            findOwnedSubject(subjectId, userId);

            resources = resourceRepository
                    .findAllByOwnerUser_IdAndSubject_IdOrderByCreatedAtDesc(
                            userId, subjectId
                    );
        }

        return resources.stream()
                .map(this::toResponse)
                .toList();
    }

    // Recupera tutti i documenti appartenenti a un gruppo.
    @Transactional(readOnly = true)
    public List<ResourceResponse> getGroupResources(Long groupId) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        requireMembership(groupId, userId);

        return resourceRepository
                .findAllByGroup_IdOrderByCreatedAtDesc(groupId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // Recupera i metadati di un documento del gruppo.
    @Transactional(readOnly = true)
    public ResourceResponse getGroupResourceById(
            Long groupId,
            Long resourceId
    ) {
        FileResource resource =
                findGroupResource(groupId, resourceId);

        return toResponse(resource);
    }

    // Recupera le informazioni di un singolo file
    @Transactional(readOnly = true)
    public ResourceResponse getById(Long id) {

        FileResource resource = findOwnedResource(id);

        return toResponse(resource);
    }

    // Scarica un documento personale.
    @Transactional(readOnly = true)
    public ResourceDownload download(Long id) {

        FileResource file = findOwnedResource(id);

        return loadDownload(file);
    }
    // Scarica un documento appartenente a un gruppo.
    @Transactional(readOnly = true)
    public ResourceDownload downloadGroupResource(
            Long groupId,
            Long resourceId
    ) {
        FileResource file =
                findGroupResource(groupId, resourceId);

        return loadDownload(file);
    }

    // Recupera il contenuto fisico di un documento autorizzato.
    private ResourceDownload loadDownload(FileResource file) {

        try {
            return new ResourceDownload(
                    storageService.load(file.getStorageKey()),
                    file.getOriginalFilename(),
                    file.getSizeBytes()
            );

        } catch (IllegalStateException | UncheckedIOException ex) {
            throw new ResourceStorageException(
                    "Il documento non è disponibile sul server.",
                    ex
            );
        }
    }

    // Elimina il record e successivamente il documento fisico
    public void delete(Long id) {

        String storageKey = transactionTemplate.execute(status -> {

            FileResource file = findOwnedResource(id);

            resourceRepository.delete(file);
            resourceRepository.flush();

            return file.getStorageKey();
        });

        deletePhysicalFile(storageKey);
    }

    // Elimina un documento appartenente a un gruppo.
    public void deleteGroupResource(
            Long groupId,
            Long resourceId
    ) {
        Long userId = currentUserIdProvider.getCurrentUserId();

        String storageKey = transactionTemplate.execute(status -> {

            // Sincronizza l'operazione con le modifiche al gruppo.
            studyGroupRepository.findByIdForUpdate(groupId)
                    .orElseThrow(() ->
                            new GroupNotFoundException(groupId)
                    );

            GroupMembership membership =
                    requireMembership(groupId, userId);

            FileResource file = resourceRepository
                    .findByIdAndGroup_Id(resourceId, groupId)
                    .orElseThrow(() ->
                            new ResourceNotFoundException(resourceId)
                    );

            GroupRole role = membership.getRole();

            boolean uploader = file.getUploadedByUser()
                    .getId()
                    .equals(userId);

            boolean moderator = role == GroupRole.OWNER
                    || role == GroupRole.MODERATOR;

            /*
             * Chi ha caricato il documento può eliminarlo.
             * OWNER e MODERATOR possono eliminare
             * anche i documenti caricati dagli altri membri.
             */
            if (!uploader && !moderator) {
                throw new GroupAccessDeniedException(
                        "Non hai i permessi per eliminare questo documento."
                );
            }

            resourceRepository.delete(file);
            resourceRepository.flush();

            return file.getStorageKey();
        });

        // Eliminiamo il file fisico soltanto dopo il commit.
        deletePhysicalFile(storageKey);
    }

    // Elimina il documento fisico dopo la rimozione dei metadati.
    private void deletePhysicalFile(String storageKey) {

        try {
            storageService.delete(storageKey);

        } catch (UncheckedIOException ex) {
            throw new ResourceStorageException(
                    "Il record è stato eliminato, ma il file fisico "
                            + "non è stato rimosso.",
                    ex
            );
        }
    }

    // Cerca un file controllando che appartenga all'utente corrente
    private FileResource findOwnedResource(Long id) {

        Long userId = currentUserIdProvider.getCurrentUserId();

        return resourceRepository
                .findByIdAndOwnerUser_Id(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException(id));
    }

    // Controlla che l'utente appartenga al gruppo.
    private GroupMembership requireMembership(
            Long groupId,
            Long userId
    ) {
        return groupMembershipRepository
                .findByGroup_IdAndUser_Id(groupId, userId)
                .orElseThrow(() ->
                        new GroupNotFoundException(groupId)
                );
    }

    // Recupera un file verificando prima l'accesso al gruppo.
    private FileResource findGroupResource(
            Long groupId,
            Long resourceId
    ) {
        Long userId = currentUserIdProvider.getCurrentUserId();

        requireMembership(groupId, userId);

        return resourceRepository
                .findByIdAndGroup_Id(resourceId, groupId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(resourceId)
                );
    }

    private Subject findOwnedSubject(Long subjectId, Long userId) {

        if (subjectId == null) {
            return null;
        }

        return subjectRepository
                .findByIdAndUser_Id(subjectId, userId)
                .orElseThrow(() -> new SubjectNotFoundException(subjectId));
    }

    /*
     * Prepara la rimozione dei file fisici quando un gruppo viene eliminato.
     *
     * Il metodo deve essere chiamato all'interno della transazione
     * che elimina il gruppo, prima della cancellazione dal database.
     */
    public void beforeDelateFiles(Long groupId) {

        if (!TransactionSynchronizationManager
                .isActualTransactionActive()
                || !TransactionSynchronizationManager
                .isSynchronizationActive()) {

            throw new IllegalStateException(
                    "La pulizia dei documenti richiede una transazione attiva."
            );
        }

        List<String> storageKeys =
                resourceRepository.findStorageKeysByGroupId(groupId);

        if (storageKeys.isEmpty()) {
            return;
        }

        /*
         * Il database elimina i metadati tramite ON DELETE CASCADE.
         * Rimuoviamo i documenti fisici soltanto dopo il commit,
         * evitando di perdere file se la transazione fallisce.
         */
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {

                    @Override
                    public void afterCommit() {

                        for (String storageKey : storageKeys) {

                            try {
                                storageService.delete(storageKey);

                            } catch (RuntimeException ex) {

                                /*
                                 * Il gruppo è già stato eliminato
                                 * dal database: registriamo l'errore
                                 * per permettere di individuare
                                 * eventuali documenti orfani.
                                 */
                                log.error(
                                        "Impossibile eliminare il documento "
                                                + "fisico {} del gruppo {}",
                                        storageKey,
                                        groupId,
                                        ex
                                );
                            }
                        }
                    }
                }
        );
    }

    // Teniamo solo il nome del documento, senza eventuali percorsi
    private String cleanFilename(String originalFilename) {

        if (originalFilename == null) {
            throw new InvalidResourceException(
                    "Il documento deve avere un nome."
            );
        }

        String filename = originalFilename
                .replace('\\', '/');

        filename = filename.substring(
                filename.lastIndexOf('/') + 1
        ).replaceAll("\\p{Cntrl}", "").trim();

        if (filename.isBlank()
                || filename.length() > 255
                || filename.equals(".")
                || filename.equals("..")) {

            throw new InvalidResourceException(
                    "Il nome del documento non è valido."
            );
        }

        return filename;
    }

    // Trasforma l'Entity nelle informazioni da restituire al client
    private ResourceResponse toResponse(FileResource resource) {

        Long subjectId = resource.getSubject() == null
                ? null
                : resource.getSubject().getId();

        return new ResourceResponse(
                resource.getId(),
                resource.getOriginalFilename(),
                resource.getContentType(),
                resource.getSizeBytes(),
                subjectId,
                resource.getCreatedAt()
        );
    }
}
