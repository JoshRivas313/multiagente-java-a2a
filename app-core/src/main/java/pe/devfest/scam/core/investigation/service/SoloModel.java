package pe.devfest.scam.core.investigation.service;

import java.util.List;

import pe.devfest.scam.core.evidence.service.EvidenceService.AnalysisInput;

/** Puerto hacia el modelo de lenguaje para el analisis de "una IA sola" (una llamada, sin herramientas). */
public interface SoloModel {

    record Answer(String risk, String summary, List<String> reasons, List<String> actions, String model) {
    }

    /** @throws pe.devfest.scam.core.common.model.DomainException si el modelo no responde o devuelve algo inutilizable */
    Answer ask(AnalysisInput input, String evidenceName);
}
