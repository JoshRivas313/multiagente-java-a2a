package pe.devfest.scam.core.evidence.service;

import java.util.List;

import pe.devfest.scam.core.evidence.model.Evidence;
import pe.devfest.scam.core.evidence.model.ExtractionStatus;

public interface EvidenceService {

    /** Entrada ya preparada para el agente visual: texto o imagen. */
    record AnalysisInput(String text, byte[] image, String mimeType) {
    }

    Evidence addFile(String caseId, String originalName, byte[] data);

    Evidence addText(String caseId, String text);

    List<Evidence> list(String caseId);

    Evidence get(String caseId, String evidenceId);

    byte[] readContent(Evidence evidence);

    Evidence saveExtraction(String evidenceId, ExtractionStatus status, String json);

    AnalysisInput prepareAnalysis(Evidence evidence);

    /** Elimina la evidencia del caso y su archivo almacenado. */
    void delete(String caseId, String evidenceId);
}
