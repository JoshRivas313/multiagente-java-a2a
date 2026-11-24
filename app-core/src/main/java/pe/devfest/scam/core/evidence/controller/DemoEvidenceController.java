package pe.devfest.scam.core.evidence.controller;

import java.util.List;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import pe.devfest.scam.core.evidence.dto.EvidenceResponse;
import pe.devfest.scam.core.evidence.service.DemoEvidenceCatalog;

@Path("/api/cases/{caseId}/evidences/demo")
@Produces(MediaType.APPLICATION_JSON)
public class DemoEvidenceController {

    private final DemoEvidenceCatalog catalog;

    @Inject
    public DemoEvidenceController(DemoEvidenceCatalog catalog) {
        this.catalog = catalog;
    }

    @GET
    public List<DemoEvidenceCatalog.DemoItem> items(@PathParam("caseId") String caseId) {
        return catalog.items();
    }

    @POST
    @Path("/{key}")
    public Response attach(@PathParam("caseId") String caseId, @PathParam("key") String key) {
        return Response.status(Response.Status.CREATED).entity(EvidenceResponse.from(catalog.attach(caseId, key))).build();
    }
}
