package pe.devfest.scam.core.investigation.model;

import java.time.Instant;

/** Evento de trazabilidad: lo que el frontend ve por SSE sale de aqui, nunca se inventa en el cliente. */
public record InvestigationEvent(Long id, String caseId, String investigationId, EventType type, String correlationId,
        String agent, String message, String payloadJson, Instant at) {
}
