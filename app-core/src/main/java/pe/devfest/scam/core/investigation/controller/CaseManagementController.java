package pe.devfest.scam.core.investigation.controller;

import jakarta.inject.Inject;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.Response;
import pe.devfest.scam.core.investigation.service.CaseManagement;

/** Eliminacion de evidencias y de casos. No toca los endpoints existentes de lectura ni de investigacion. */
@Path("/api/cases")
public class CaseManagementController {

    private final CaseManagement management;

    @Inject
    public CaseManagementController(CaseManagement management) {
        this.management = management;
    }

    @DELETE
    @Path("/{caseId}/evidences/{evidenceId}")
    public Response deleteEvidence(@PathParam("caseId") String caseId, @PathParam("evidenceId") String evidenceId) {
        management.deleteEvidence(caseId, evidenceId);
        return Response.noContent().build();
    }

    @DELETE
    @Path("/{caseId}")
    public Response deleteCase(@PathParam("caseId") String caseId) {
        management.deleteCase(caseId);
        return Response.noContent().build();
    }
}
