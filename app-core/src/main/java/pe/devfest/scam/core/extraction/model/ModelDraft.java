package pe.devfest.scam.core.extraction.model;

import java.util.List;

import pe.devfest.scam.contracts.ExtractedClaim;

/**
 * Borrador devuelto por el modelo. Es contenido NO confiable hasta que
 * {@link ExtractionSanitizer} lo valida contra el texto observado.
 */
public record ModelDraft(
        String extractedText,
        List<String> urls,
        List<String> senders,
        List<String> organizations,
        List<ExtractedClaim> claims) { // reservado: el modelo ya no genera afirmaciones; se ignoran si llegan
}
