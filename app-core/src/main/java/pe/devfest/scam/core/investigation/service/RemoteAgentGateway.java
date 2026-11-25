package pe.devfest.scam.core.investigation.service;

import pe.devfest.scam.contracts.AuditRequest;
import pe.devfest.scam.contracts.AuditResponse;
import pe.devfest.scam.core.investigation.service.AgentGateway.AgentCall;
import pe.devfest.scam.core.investigation.service.AgentGateway.AgentStatus;

/**
 * Puerto hacia los agentes que viven FUERA de Core y se alcanzan por A2A. Hoy solo hay uno: el auditor (Argos).
 * La implementacion habla A2A real (Agent Card, JSON-RPC, ciclo de vida de la tarea).
 */
public interface RemoteAgentGateway {

    /** Estado del agente remoto segun su Agent Card. */
    AgentStatus status(String agentId);

    /** Delega la auditoria; los estados de la tarea remota se notifican a {@code call.observer()}. */
    AuditResponse audit(AgentCall call, AuditRequest request);
}
