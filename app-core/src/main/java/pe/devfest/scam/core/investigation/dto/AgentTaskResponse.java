package pe.devfest.scam.core.investigation.dto;

import java.time.Instant;

import pe.devfest.scam.core.investigation.model.AgentTask;

public record AgentTaskResponse(String id, String investigationId, String agent, String kind, int round, String state, String a2aTaskId,
        String contextId, String correlationId, String summary, String error, Instant createdAt, Instant updatedAt) {

    public static AgentTaskResponse from(AgentTask t) {
        return new AgentTaskResponse(t.id(), t.investigationId(), t.agent(), t.kind().name(), t.round(), t.state(), t.a2aTaskId(),
                t.contextId(), t.correlationId(), t.summary(), t.error(), t.createdAt(), t.updatedAt());
    }
}
