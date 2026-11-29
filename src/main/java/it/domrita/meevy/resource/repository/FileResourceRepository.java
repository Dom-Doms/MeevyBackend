
package it.domrita.meevy.resource.repository;

import it.domrita.meevy.resource.model.FileResource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FileResourceRepository
        extends JpaRepository<FileResource, Long> {

    // Tutti i file di un utente, dal più recente
    List<FileResource> findAllByOwnerUser_IdOrderByCreatedAtDesc(
            Long userId
    );

    // File di una specifica materia appartenenti all'utente
    List<FileResource> findAllByOwnerUser_IdAndSubject_IdOrderByCreatedAtDesc(
            Long userId,
            Long subjectId
    );

    // Cerca il file controllando anche chi ne è il proprietario
    Optional<FileResource> findByIdAndOwnerUser_Id(
            Long id,
            Long userId
    );

    // Recupera i documenti di un gruppo, dal più recente.
    List<FileResource> findAllByGroup_IdOrderByCreatedAtDesc(
            Long groupId
    );

    // Cerca un documento verificando che appartenga al gruppo.
    Optional<FileResource> findByIdAndGroup_Id(
            Long id,
            Long groupId
    );

    // Recupera le chiavi dei file fisici prima di eliminare il gruppo.
    @Query("""
        SELECT r.storageKey
        FROM FileResource r
        WHERE r.group.id = :groupId
        """)
    List<String> findStorageKeysByGroupId(
            @Param("groupId") Long groupId
    );
}
