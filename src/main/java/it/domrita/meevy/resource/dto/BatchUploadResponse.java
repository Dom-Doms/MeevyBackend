
package it.domrita.meevy.resource.dto;

import java.util.List;

// Riepilogo del caricamento multiplo.
public record BatchUploadResponse(
        int total,
        int uploaded,
        int failed,
        List<BatchFileResult> results
) {
}
