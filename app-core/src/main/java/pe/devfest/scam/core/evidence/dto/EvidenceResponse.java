package pe.devfest.scam.core.evidence.dto;

import java.time.Instant;

import pe.devfest.scam.core.evidence.model.Evidence;

public record EvidenceResponse(String id, String caseId, String kind, String name, String mimeType, long sizeBytes, String sha256,
        String extractionStatus, String textPreview, Instant addedAt, String contentUrl) {

    public static EvidenceResponse from(Evidence e) {
        String preview = e.textContent() == null ? null
                : (e.textContent().length() > 400 ? e.textContent().substring(0, 400) + "..." : e.textContent());
        return new EvidenceResponse(e.id(), e.caseId(), e.kind().name(), e.originalName(), e.mimeType(), e.sizeBytes(), e.sha256(),
                e.extractionStatus().name(), preview, e.addedAt(), "/api/cases/" + e.caseId() + "/evidences/" + e.id() + "/content");
    }
}
