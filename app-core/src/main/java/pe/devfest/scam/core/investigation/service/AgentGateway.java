package pe.devfest.scam.core.investigation.service;

import java.util.List;
import java.util.function.Consumer;

import pe.devfest.scam.contracts.AuditRequest;
import pe.devfest.scam.contracts.AuditResponse;
import pe.devfest.scam.contracts.InvestigationRequest;
import pe.devfest.scam.contracts.InvestigationResponse;
import pe.devfest.scam.contracts.VisualResponse;
import pe.devfest.scam.contracts.VisualRequest;

/**
 * Puerto hacia los agentes remotos. La implementacion habla A2A real (ver {@code a2a/A2aAgentGateway});
 * el dominio y los casos de uso no conocen el protocolo.
 */
public interface AgentGateway {

    /** Observacion del ciclo de vida de la tarea remota (SUBMITTED, WORKING, COMPLETED, FAILED...). */
    record TaskObservation(String agentId, String a2aTaskId, String contextId, String state, String detail) {
    }

    /** Contexto de una llamada: identificador de correlacion y observador de estados. */
    record AgentCall(String correlationId, Consumer<TaskObservation> observer) {
    }

    /** @param transport "A2A" (agente remoto) o "LOCAL" (capacidad interna de Rastro Core) */
    record AgentStatus(String agentId, String name, String url, boolean available, String description, List<String> skills,
            String protocolVersion, String error, String transport) {

        public AgentStatus(String agentId, String name, String url, boolean available, String description, List<String> skills,
                String protocolVersion, String error) {
            this(agentId, name, url, available, description, skills, protocolVersion, error, "A2A");
        }
    }

    /** El agente no respondio (conexion rechazada, tiempo agotado, Agent Card inaccesible). Reintentable. */
    class AgentUnavailableException extends RuntimeException {
        public AgentUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** El agente respondio pero la tarea termino en error o con un resultado invalido. No se reintenta. */
    class AgentTaskFailedException extends RuntimeException {
        public AgentTaskFailedException(String message) {
            super(message);
        }
    }

    /** Como se alcanza al agente: "A2A" (red, protocolo real) o "LOCAL" (en proceso). */
    default String transportOf(String agentId) {
        return "A2A";
    }

    List<AgentStatus> discover();

    VisualResponse extract(AgentCall call, VisualRequest request, byte[] image);

    InvestigationResponse investigate(AgentCall call, InvestigationRequest request);

    AuditResponse audit(AgentCall call, AuditRequest request);
}
