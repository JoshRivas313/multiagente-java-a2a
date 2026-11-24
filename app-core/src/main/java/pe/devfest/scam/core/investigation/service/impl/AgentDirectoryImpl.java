package pe.devfest.scam.core.investigation.service.impl;

import java.util.List;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import pe.devfest.scam.core.investigation.service.AgentDirectory;
import pe.devfest.scam.core.investigation.service.AgentGateway;
import pe.devfest.scam.core.investigation.service.AgentGateway.AgentStatus;

@ApplicationScoped
public class AgentDirectoryImpl implements AgentDirectory {

    private final AgentGateway gateway;

    @Inject
    public AgentDirectoryImpl(AgentGateway gateway) {
        this.gateway = gateway;
    }

    @Override
    public List<AgentStatus> agents() {
        return gateway.discover();
    }
}
