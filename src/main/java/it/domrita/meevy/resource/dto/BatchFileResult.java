
package it.domrita.meevy.resource.dto;

// Risultato di un singolo file all'interno del batch.
public record BatchFileResult(
        int index,
        String filename,
        boolean uploaded,
        ResourceResponse resource,
        String errorCode,
        String message
) {
}
