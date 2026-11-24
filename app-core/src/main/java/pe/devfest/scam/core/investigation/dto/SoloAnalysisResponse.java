package pe.devfest.scam.core.investigation.dto;

import java.time.Instant;
import java.util.List;

import pe.devfest.scam.core.investigation.model.SoloAnalysis;

public record SoloAnalysisResponse(String caseId, String evidenceName, String model, String risk, String summary, List<String> reasons,
        List<String> actions, long durationMs, Instant generatedAt, String method) {

    /** Descripcion fija de como se obtuvo: lo que la UI muestra para que nadie lo confunda con el equipo de agentes. */
    static final String METHOD = "Una sola llamada a Gemma, sin herramientas Java, sin fuentes de verificación y sin auditoría.";

    public static SoloAnalysisResponse from(SoloAnalysis a) {
        return new SoloAnalysisResponse(a.caseId(), a.evidenceName(), a.model(), a.risk(), a.summary(), a.reasons(), a.actions(),
                a.durationMs(), a.generatedAt(), METHOD);
    }
}
