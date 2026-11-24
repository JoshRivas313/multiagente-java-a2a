package pe.devfest.scam.core.investigation.model;

import java.time.Instant;

/** Tarea delegada a un agente via A2A. {@code state} replica el estado A2A (SUBMITTED, WORKING, COMPLETED, FAILED...). */
public record AgentTask(String id, String investigationId, String caseId, String agent, TaskKind kind, int round, String state,
        String a2aTaskId, String contextId, String correlationId, String summary, String error, Instant createdAt, Instant updatedAt) {

    public AgentTask withState(String newState, String newA2aTaskId, String newContextId, Instant now) {
        return new AgentTask(id, investigationId, caseId, agent, kind, round, newState,
                newA2aTaskId != null ? newA2aTaskId : a2aTaskId, newContextId != null ? newContextId : contextId,
                correlationId, summary, error, createdAt, now);
    }

    public AgentTask finished(String newState, String newSummary, String newError, Instant now) {
        return new AgentTask(id, investigationId, caseId, agent, kind, round, newState, a2aTaskId, contextId, correlationId,
                newSummary, newError, createdAt, now);
    }
}
