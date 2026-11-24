package pe.devfest.scam.core.investigation.controller;

import java.util.List;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import pe.devfest.scam.core.investigation.dto.AgentStatusResponse;
import pe.devfest.scam.core.investigation.service.AgentDirectory;

@Path("/api/agents")
@Produces(MediaType.APPLICATION_JSON)
public class AgentStatusController {

    private final AgentDirectory directory;

    @Inject
    public AgentStatusController(AgentDirectory directory) {
        this.directory = directory;
    }

    /** Descubrimiento A2A en vivo: lee la Agent Card de cada agente. */
    @GET
    public List<AgentStatusResponse> agents() {
        return directory.agents().stream().map(AgentStatusResponse::from).toList();
    }
}
