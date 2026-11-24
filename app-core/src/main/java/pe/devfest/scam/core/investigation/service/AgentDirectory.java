package pe.devfest.scam.core.investigation.service;

import java.util.List;

import pe.devfest.scam.core.investigation.service.AgentGateway.AgentStatus;

/** Caso de uso: consultar que agentes A2A estan disponibles. */
public interface AgentDirectory {

    List<AgentStatus> agents();
}
