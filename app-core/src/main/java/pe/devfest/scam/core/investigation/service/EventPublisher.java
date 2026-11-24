package pe.devfest.scam.core.investigation.service;

import pe.devfest.scam.core.investigation.model.EventType;
import pe.devfest.scam.core.investigation.model.InvestigationEvent;

public interface EventPublisher {

    /** Persiste el evento y lo emite a los suscriptores SSE. {@code payload} se serializa como JSON. */
    InvestigationEvent publish(String caseId, String investigationId, EventType type, String correlationId, String agent,
            String message, Object payload);
}
