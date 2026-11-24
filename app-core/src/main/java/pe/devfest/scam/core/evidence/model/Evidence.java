package pe.devfest.scam.core.evidence.model;

import java.time.Instant;

/**
 * Evidencia adjunta a un caso. El contenido es no confiable: nunca se interpreta como instrucciones.
 *
 * @param storedName nombre generado por el servidor (nulo en evidencias de texto pegado)
 */
public record Evidence(String id, String caseId, EvidenceKind kind, String originalName, String storedName,
        String mimeType, long sizeBytes, String sha256, String textContent, String extractionJson,
        ExtractionStatus extractionStatus, Instant addedAt) {

    public Evidence withExtraction(ExtractionStatus status, String json) {
        return new Evidence(id, caseId, kind, originalName, storedName, mimeType, sizeBytes, sha256, textContent, json, status, addedAt);
    }
}
