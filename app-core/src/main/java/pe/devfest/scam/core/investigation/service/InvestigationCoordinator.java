package pe.devfest.scam.core.investigation.service;

import java.util.List;

import pe.devfest.scam.core.investigation.model.AgentTask;
import pe.devfest.scam.core.investigation.model.Investigation;

/** Caso de uso: coordina la delegacion A2A entre los agentes y consolida resultados. */
public interface InvestigationCoordinator {

    /** Registra la investigacion y la ejecuta en segundo plano; el progreso se publica por eventos. */
    Investigation start(String caseId, String trigger);

    List<Investigation> list(String caseId);

    List<AgentTask> tasks(String caseId);

    boolean isRunning(String caseId);

    /** Espera a que termine la ejecucion en curso del caso (uso en pruebas y apagado ordenado). */
    void awaitIdle(String caseId, long timeoutMillis) throws InterruptedException;
}
