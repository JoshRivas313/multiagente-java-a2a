package pe.devfest.scam.core.investigation.dto;

import java.util.List;

import pe.devfest.scam.core.investigation.service.AgentGateway.AgentStatus;

public record AgentStatusResponse(String id, String name, String url, boolean available, String description, List<String> skills,
        String protocolVersion, String error, String transport) {

    public static AgentStatusResponse from(AgentStatus s) {
        return new AgentStatusResponse(s.agentId(), s.name(), s.url(), s.available(), s.description(), s.skills(), s.protocolVersion(), s.error(), s.transport());
    }
}
