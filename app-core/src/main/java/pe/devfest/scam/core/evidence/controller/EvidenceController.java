package pe.devfest.scam.core.evidence.controller;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;

import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import pe.devfest.scam.core.common.model.DomainException;
import pe.devfest.scam.core.evidence.dto.AddTextRequest;
import pe.devfest.scam.core.evidence.dto.EvidenceResponse;
import pe.devfest.scam.core.evidence.model.Evidence;
import pe.devfest.scam.core.evidence.model.EvidenceKind;
import pe.devfest.scam.core.evidence.service.EvidenceService;

@Path("/api/cases/{caseId}/evidences")
public class EvidenceController {

    private final EvidenceService evidence;

    @Inject
    public EvidenceController(EvidenceService evidence) {
        this.evidence = evidence;
    }

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public List<EvidenceResponse> list(@PathParam("caseId") String caseId) {
        return evidence.list(caseId).stream().map(EvidenceResponse::from).toList();
    }

    @POST
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Produces(MediaType.APPLICATION_JSON)
    public Response upload(@PathParam("caseId") String caseId, @RestForm("file") FileUpload file) {
        if (file == null) {
            throw DomainException.invalid("Adjunta un archivo en el campo \"file\".");
        }
        try {
            byte[] data = Files.readAllBytes(file.uploadedFile());
            Evidence e = evidence.addFile(caseId, file.fileName(), data);
            return Response.status(Response.Status.CREATED).entity(EvidenceResponse.from(e)).build();
        } catch (IOException ex) {
            throw DomainException.invalid("No se pudo leer el archivo recibido.");
        }
    }

    @POST
    @Path("/text")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response addText(@PathParam("caseId") String caseId, AddTextRequest request) {
        Evidence e = evidence.addText(caseId, request == null ? null : request.text());
        return Response.status(Response.Status.CREATED).entity(EvidenceResponse.from(e)).build();
    }

    /** Vista previa: se sirve con el tipo detectado por el servidor y bloqueada para ejecucion en el navegador. */
    @GET
    @Path("/{evidenceId}/content")
    public Response content(@PathParam("caseId") String caseId, @PathParam("evidenceId") String evidenceId) {
        Evidence e = evidence.get(caseId, evidenceId);
        byte[] data = evidence.readContent(e);
        String type = e.kind() == EvidenceKind.TEXT ? "text/plain; charset=utf-8" : e.mimeType();
        return Response.ok(data, type)
                .header("Content-Disposition", "inline; filename=\"evidencia." + (e.kind() == EvidenceKind.PDF ? "pdf" : e.kind() == EvidenceKind.TEXT ? "txt" : "img") + "\"")
                .header("Content-Security-Policy", "sandbox; default-src 'none'; img-src 'self'")
                .header("Cache-Control", "private, max-age=300")
                .build();
    }
}
