package pe.devfest.scam.core.investigation.controller;

import java.net.URI;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import pe.devfest.scam.core.common.model.DomainException;
import pe.devfest.scam.core.investigation.dto.AgentTaskResponse;
import pe.devfest.scam.core.investigation.dto.InvestigationResponse;
import pe.devfest.scam.core.investigation.model.RunOptions;
import pe.devfest.scam.core.investigation.service.InvestigationCoordinator;
import pe.devfest.scam.core.investigation.service.SoloAnalysisService;

@RestController
@RequestMapping(path = "/api/cases/{caseId}", produces = MediaType.APPLICATION_JSON_VALUE)
public class InvestigationController {

    private final InvestigationCoordinator coordinator;
    private final SoloAnalysisService solo;

    @Autowired
    public InvestigationController(InvestigationCoordinator coordinator, SoloAnalysisService solo) {
        this.coordinator = coordinator;
        this.solo = solo;
    }

    /** Inicia (o reinicia tras agregar evidencia) la investigacion. Responde 202: el progreso llega por SSE. */
    @PostMapping("/investigations")
    public ResponseEntity<InvestigationResponse> start(@PathVariable("caseId") String caseId,
            @RequestParam(name = "auditoria", required = false) String auditoria, @RequestParam(name = "fuentes", required = false) String fuentes) {
        if (solo.isRunning(caseId)) {
            // Dos consumidores de CPU a la vez falsearian los tiempos de ambos (igual que a la inversa en SoloAnalysisServiceImpl).
            throw DomainException.conflict("Hay un análisis de una IA sola en curso. Espera a que termine para investigar con el equipo.");
        }
        RunOptions options;
        try {
            options = RunOptions.parse(auditoria, fuentes);
        } catch (IllegalArgumentException e) {
            throw DomainException.invalid(e.getMessage());
        }
        var inv = coordinator.start(caseId, coordinator.list(caseId).isEmpty() ? "investigación inicial" : "nueva evidencia", options);
        return ResponseEntity.accepted().location(URI.create("/api/cases/" + caseId + "/investigations/" + inv.id()))
                .body(InvestigationResponse.from(inv));
    }

    @GetMapping("/investigations")
    public List<InvestigationResponse> list(@PathVariable("caseId") String caseId) {
        return coordinator.list(caseId).stream().map(InvestigationResponse::from).toList();
    }

    @GetMapping("/investigations/{investigationId}")
    public InvestigationResponse get(@PathVariable("caseId") String caseId, @PathVariable("investigationId") String investigationId) {
        return InvestigationResponse.from(coordinator.get(caseId, investigationId));
    }

    @GetMapping("/tasks")
    public List<AgentTaskResponse> tasks(@PathVariable("caseId") String caseId) {
        return coordinator.tasks(caseId).stream().map(AgentTaskResponse::from).toList();
    }
}
