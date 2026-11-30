package it.domrita.meevy.resource.controller;

import it.domrita.meevy.resource.dto.ResourceDownload;
import it.domrita.meevy.resource.dto.ResourceResponse;
import it.domrita.meevy.resource.service.ResourceService;

import lombok.RequiredArgsConstructor;

import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import it.domrita.meevy.resource.dto.BatchUploadResponse;
import it.domrita.meevy.resource.service.BatchUploadService;


import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/groups/{groupId}/resources")
@RequiredArgsConstructor
public class GroupResourceController {

    private final ResourceService resourceService;

    private final BatchUploadService batchUploadService;


    // Carica un documento nel gruppo.
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResourceResponse> upload(
            @PathVariable Long groupId,
            @RequestPart("file") MultipartFile file
    ) {

        ResourceResponse response =
                resourceService.uploadToGroup(groupId, file);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    // Recupera tutti i documenti del gruppo.
    @GetMapping
    public ResponseEntity<List<ResourceResponse>> getAll(
            @PathVariable Long groupId
    ) {

        return ResponseEntity.ok(
                resourceService.getGroupResources(groupId)
        );
    }

    // Recupera soltanto i metadati di un documento.
    @GetMapping("/{resourceId}")
    public ResponseEntity<ResourceResponse> getById(
            @PathVariable Long groupId,
            @PathVariable Long resourceId
    ) {

        return ResponseEntity.ok(
                resourceService.getGroupResourceById(
                        groupId,
                        resourceId
                )
        );
    }

    // Scarica il contenuto fisico del documento.
    @GetMapping("/{resourceId}/download")
    public ResponseEntity<Resource> download(
            @PathVariable Long groupId,
            @PathVariable Long resourceId
    ) {

        ResourceDownload download =
                resourceService.downloadGroupResource(
                        groupId,
                        resourceId
                );

        // Manteniamo il nome originale del documento.
        ContentDisposition disposition =
                ContentDisposition.attachment()
                        .filename(
                                download.filename(),
                                StandardCharsets.UTF_8
                        )
                        .build();

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(download.sizeBytes())
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        disposition.toString()
                )
                .header("X-Content-Type-Options", "nosniff")
                .body(download.content());
    }

    // Elimina un documento se l'utente è autorizzato.
    @DeleteMapping("/{resourceId}")
    public ResponseEntity<Void> delete(
            @PathVariable Long groupId,
            @PathVariable Long resourceId
    ) {

        resourceService.deleteGroupResource(
                groupId,
                resourceId
        );

        return ResponseEntity.noContent().build();
    }


    // Caricamento concorrente di più documenti personali.
    @PostMapping(
            value = "/batch",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<BatchUploadResponse> uploadBatch(
            @RequestPart("files") MultipartFile[] files,
            @RequestParam(required = false) Long subjectId
    ) {
        return ResponseEntity.ok(
                batchUploadService.uploadPersonal(files, subjectId)
        );
    }

}