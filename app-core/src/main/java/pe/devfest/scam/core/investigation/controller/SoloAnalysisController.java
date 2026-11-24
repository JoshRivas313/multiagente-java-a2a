package pe.devfest.scam.core.investigation.controller;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import pe.devfest.scam.core.investigation.dto.SoloAnalysisResponse;
import pe.devfest.scam.core.investigation.service.SoloAnalysisService;

/**
 * "Una IA sola": contraste didactico con el equipo de agentes. No crea investigaciones, tareas A2A ni hallazgos, y no cambia el
 * estado del caso.
 */
@Path("/api/cases/{caseId}/solo-analysis")
@Produces(MediaType.APPLICATION_JSON)
public class SoloAnalysisController {

    private final SoloAnalysisService solo;

    @Inject
    public SoloAnalysisController(SoloAnalysisService solo) {
        this.solo = solo;
    }

    /** Ejecuta el analisis (bloquea hasta que Gemma responde). */
    @POST
    public SoloAnalysisResponse run(@PathParam("caseId") String caseId) {
        return SoloAnalysisResponse.from(solo.run(caseId));
    }

    /** Ultimo analisis de esta sesion del servidor, o 204 si todavia no hay ninguno. */
    @GET
    public Response last(@PathParam("caseId") String caseId) {
        return solo.last(caseId).map(a -> Response.ok(SoloAnalysisResponse.from(a)).build()).orElseGet(() -> Response.noContent().build());
    }
}
