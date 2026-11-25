package pe.devfest.scam.core.investigation.service;

/** Puerto hacia agentes que viven FUERA de Core y se alcanzan por A2A. La implementacion habla A2A real. */
public interface RemoteAgentGateway extends AgentGateway {

    /** Estado de un agente remoto concreto, segun su Agent Card (no consulta a los demas). */
    AgentStatus status(String agentId);
}
