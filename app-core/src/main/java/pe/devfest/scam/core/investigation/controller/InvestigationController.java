package pe.devfest.scam.core.investigation.controller;

import java.util.List;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.QueryParam;
import pe.devfest.scam.core.common.model.DomainException;
import pe.devfest.scam.core.investigation.model.RunOptions;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import pe.devfest.scam.core.investigation.dto.AgentTaskResponse;
import pe.devfest.scam.core.investigation.dto.InvestigationResponse;
import pe.devfest.scam.core.investigation.service.InvestigationCoordinator;

@Path("/api/cases/{caseId}")
@Produces(MediaType.APPLICATION_JSON)
public class InvestigationController {

    private final InvestigationCoordinator coordinator;

    @Inject
    public InvestigationController(InvestigationCoordinator coordinator) {
        this.coordinator = coordinator;
    }

    /** Inicia (o reinicia tras agregar evidencia) la investigacion. Responde 202: el progreso llega por SSE. */
    @POST
    @Path("/investigations")
    public Response start(@PathParam("caseId") String caseId, @QueryParam("auditoria") String auditoria, @QueryParam("fuentes") String fuentes) {
        RunOptions options;
        try {
            options = RunOptions.parse(auditoria, fuentes);
        } catch (IllegalArgumentException e) {
            throw DomainException.invalid(e.getMessage());
        }
        var inv = coordinator.start(caseId, coordinator.list(caseId).isEmpty() ? "investigacion inicial" : "nueva evidencia", options);
        return Response.accepted(InvestigationResponse.from(inv)).build();
    }

    @GET
    @Path("/investigations")
    public List<InvestigationResponse> list(@PathParam("caseId") String caseId) {
        return coordinator.list(caseId).stream().map(InvestigationResponse::from).toList();
    }

    @GET
    @Path("/tasks")
    public List<AgentTaskResponse> tasks(@PathParam("caseId") String caseId) {
        return coordinator.tasks(caseId).stream().map(AgentTaskResponse::from).toList();
    }
}
