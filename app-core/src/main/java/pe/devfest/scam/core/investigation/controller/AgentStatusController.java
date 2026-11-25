package pe.devfest.scam.core.investigation.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import pe.devfest.scam.core.investigation.dto.AgentStatusResponse;
import pe.devfest.scam.core.investigation.service.AgentDirectory;

@RestController
@RequestMapping(path = "/api/agents", produces = MediaType.APPLICATION_JSON_VALUE)
public class AgentStatusController {

    private final AgentDirectory directory;

    @Autowired
    public AgentStatusController(AgentDirectory directory) {
        this.directory = directory;
    }

    /** Descubrimiento A2A en vivo: lee la Agent Card de cada agente. */
    @GetMapping
    public List<AgentStatusResponse> agents() {
        return directory.agents().stream().map(AgentStatusResponse::from).toList();
    }
}
