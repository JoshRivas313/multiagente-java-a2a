package pe.devfest.scam.core.investigation.service;

import java.util.Optional;

import pe.devfest.scam.core.investigation.model.SoloAnalysis;

/** Caso de uso "una IA sola": analiza la evidencia del caso con una unica llamada a Gemma, para contrastarla con el equipo. */
public interface SoloAnalysisService {

    SoloAnalysis run(String caseId);

    /** Ultimo analisis de esta sesion del servidor (se guarda en memoria, no en la base de datos). */
    Optional<SoloAnalysis> last(String caseId);

    /** Si hay un analisis de una IA sola en curso para el caso (el equipo no debe arrancar a la vez: competirian por el mismo modelo). */
    boolean isRunning(String caseId);
}
