package pe.devfest.scam.core.investigation.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonRawValue;

import pe.devfest.scam.core.investigation.model.InvestigationEvent;

/** Evento tal como lo recibe el frontend (SSE o historial). {@code payload} es JSON ya serializado por el backend. */
public record EventResponse(Long id, String caseId, String investigationId, String type, String correlationId, String agent,
        String message, @JsonRawValue String payload, Instant at) {

    public static EventResponse from(InvestigationEvent e) {
        return new EventResponse(e.id(), e.caseId(), e.investigationId(), e.type().name(), e.correlationId(), e.agent(), e.message(),
                e.payloadJson(), e.at());
    }
}
