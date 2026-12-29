package pe.devfest.scam.core.investigation.service;

import java.util.List;

import pe.devfest.scam.core.investigation.model.AgentTask;
import pe.devfest.scam.core.investigation.model.Investigation;

/** Caso de uso: coordina la delegacion A2A entre los agentes y consolida resultados. */
public interface InvestigationCoordinator {

    /** Registra la investigacion y la ejecuta en segundo plano; el progreso se publica por eventos. */
    default Investigation start(String caseId, String trigger) {
        return start(caseId, trigger, pe.devfest.scam.core.investigation.model.RunOptions.DEFAULT);
    }

    /** Igual que {@link #start(String, String)} con opciones de ejecucion (auditoria y perfil de fuentes). */
    Investigation start(String caseId, String trigger, pe.devfest.scam.core.investigation.model.RunOptions options);

    List<Investigation> list(String caseId);

    /** @throws pe.devfest.scam.core.common.model.DomainException si no existe o no pertenece al caso */
    Investigation get(String caseId, String investigationId);

    List<AgentTask> tasks(String caseId);

    boolean isRunning(String caseId);

    /** Espera a que termine la ejecucion en curso del caso (uso en pruebas y apagado ordenado). */
    void awaitIdle(String caseId, long timeoutMillis) throws InterruptedException;
}
