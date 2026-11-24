package pe.devfest.scam.core.casefile.controller;

import java.util.List;

import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import pe.devfest.scam.core.casefile.dto.CaseResponse;
import pe.devfest.scam.core.casefile.dto.CreateCaseRequest;
import pe.devfest.scam.core.casefile.service.CaseFileService;
import pe.devfest.scam.core.common.model.DomainException;

@Path("/api/cases")
@Produces(MediaType.APPLICATION_JSON)
public class CaseFileController {

    private final CaseFileService cases;

    @Inject
    public CaseFileController(CaseFileService cases) {
        this.cases = cases;
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public Response create(CreateCaseRequest request) {
        if (request == null) {
            throw DomainException.invalid("Falta el cuerpo de la solicitud.");
        }
        CaseResponse response = CaseResponse.from(cases.create(request.title(), request.description()));
        return Response.status(Response.Status.CREATED).entity(response).build();
    }

    @GET
    public List<CaseResponse> list() {
        return cases.recent(30).stream().map(CaseResponse::from).toList();
    }

    @GET
    @Path("/{id}")
    public CaseResponse get(@PathParam("id") String id) {
        return CaseResponse.from(cases.get(id));
    }
}
