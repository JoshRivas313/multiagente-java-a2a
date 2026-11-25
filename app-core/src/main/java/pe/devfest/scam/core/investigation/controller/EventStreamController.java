package pe.devfest.scam.core.investigation.controller;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import jakarta.annotation.PreDestroy;
import pe.devfest.scam.core.casefile.service.CaseFileService;
import pe.devfest.scam.core.investigation.dto.EventResponse;
import pe.devfest.scam.core.investigation.service.EventStream;

@RestController
@RequestMapping("/api/cases/{caseId}/events")
public class EventStreamController {

    private static final long HEARTBEAT_SECONDS = 15;

    private final EventStream stream;
    private final CaseFileService cases;
    private final ScheduledExecutorService heartbeats = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "sse-heartbeat");
        t.setDaemon(true);
        return t;
    });

    @Autowired
    public EventStreamController(EventStream stream, CaseFileService cases) {
        this.stream = stream;
        this.cases = cases;
    }

    /** SSE: eventos en vivo. Cada elemento lleva su id; el cliente deduplica contra el historial. */
    @GetMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter live(@PathVariable("caseId") String caseId) {
        cases.get(caseId);   // valida el caso antes de abrir el flujo
        SseEmitter emitter = new SseEmitter(0L);
        // Primero se suscribe al flujo vivo y despues se emite "hello": cuando el cliente recibe ese primer elemento
        // (que fuerza el envio de cabeceras y marca la conexion como abierta) ya no puede perder ningun evento.
        EventStream.Subscription subscription = stream.subscribe(caseId, e -> send(emitter, EventResponse.from(e)));
        ScheduledFuture<?> heartbeat = heartbeats.scheduleAtFixedRate(
                () -> send(emitter, heartbeat(caseId, "keepalive")), HEARTBEAT_SECONDS, HEARTBEAT_SECONDS, TimeUnit.SECONDS);
        Runnable cleanup = () -> {
            subscription.close();
            heartbeat.cancel(false);
        };
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(e -> cleanup.run());
        send(emitter, heartbeat(caseId, "connected"));
        return emitter;
    }

    @GetMapping(path = "/history", produces = MediaType.APPLICATION_JSON_VALUE)
    public List<EventResponse> history(@PathVariable("caseId") String caseId) {
        cases.get(caseId);
        return stream.history(caseId).stream().map(EventResponse::from).toList();
    }

    private static EventResponse heartbeat(String caseId, String message) {
        return new EventResponse(null, caseId, null, "HEARTBEAT", null, null, message, null, null);
    }

    /** SseEmitter no admite envios concurrentes: el heartbeat y la difusion de eventos se serializan por emisor. */
    private static void send(SseEmitter emitter, EventResponse response) {
        synchronized (emitter) {
            try {
                emitter.send(SseEmitter.event().data(response, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException e) {
                emitter.completeWithError(e);
            }
        }
    }

    @PreDestroy
    void shutdown() {
        heartbeats.shutdownNow();
    }
}
