package pe.devfest.scam.core.investigation.model;

import java.time.Instant;
import java.util.List;

/**
 * Respuesta de UNA sola llamada a Gemma, sin herramientas, sin fuentes y sin auditoria. Existe solo para contrastarla con el
 * equipo de agentes; no forma parte de la investigacion ni modifica el caso.
 */
public record SoloAnalysis(String caseId, String evidenceName, String model, String risk, String summary, List<String> reasons,
        List<String> actions, long durationMs, Instant generatedAt) {
}
