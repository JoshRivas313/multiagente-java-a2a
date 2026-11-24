package pe.devfest.scam.core.investigation.controller;

import java.time.Duration;
import java.util.List;

import org.jboss.resteasy.reactive.RestStreamElementType;

import io.smallrye.common.annotation.Blocking;
import io.smallrye.mutiny.Multi;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import pe.devfest.scam.core.casefile.service.CaseFileService;
import pe.devfest.scam.core.investigation.dto.EventResponse;
import pe.devfest.scam.core.investigation.service.EventStream;

@Path("/api/cases/{caseId}/events")
public class EventStreamController {

    private final EventStream stream;
    private final CaseFileService cases;

    @Inject
    public EventStreamController(EventStream stream, CaseFileService cases) {
        this.stream = stream;
        this.cases = cases;
    }

    /** SSE: eventos en vivo. Cada elemento lleva su id; el cliente deduplica contra el historial. */
    @GET
    @Blocking // valida el caso en la base de datos antes de abrir el flujo
    @Produces(MediaType.SERVER_SENT_EVENTS)
    @RestStreamElementType(MediaType.APPLICATION_JSON)
    public Multi<EventResponse> live(@PathParam("caseId") String caseId) {
        cases.get(caseId);
        EventResponse hello = new EventResponse(null, caseId, null, "HEARTBEAT", null, null, "connected", null, null);
        Multi<EventResponse> heartbeat = Multi.createFrom().ticks().every(Duration.ofSeconds(15))
                .map(t -> new EventResponse(null, caseId, null, "HEARTBEAT", null, null, "keepalive", null, null));
        // Primero se suscribe al flujo vivo y despues se emite "hello": cuando el cliente recibe ese primer elemento
        // (que fuerza el envio de cabeceras y marca la conexion como abierta) ya no puede perder ningun evento.
        return Multi.createBy().merging().streams(stream.stream(caseId).map(EventResponse::from), heartbeat, Multi.createFrom().item(hello));
    }

    @GET
    @Path("/history")
    @Produces(MediaType.APPLICATION_JSON)
    public List<EventResponse> history(@PathParam("caseId") String caseId) {
        cases.get(caseId);
        return stream.history(caseId).stream().map(EventResponse::from).toList();
    }
}
