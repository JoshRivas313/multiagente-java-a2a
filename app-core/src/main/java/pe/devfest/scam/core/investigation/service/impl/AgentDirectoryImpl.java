package pe.devfest.scam.core.investigation.service.impl;

import java.util.List;

import pe.devfest.scam.core.investigation.service.AgentDirectory;
import pe.devfest.scam.core.investigation.service.AgentGateway;
import pe.devfest.scam.core.investigation.service.AgentGateway.AgentStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class AgentDirectoryImpl implements AgentDirectory {

    private final AgentGateway gateway;

    @Autowired
    public AgentDirectoryImpl(AgentGateway gateway) {
        this.gateway = gateway;
    }

    @Override
    public List<AgentStatus> agents() {
        return gateway.discover();
    }
}
