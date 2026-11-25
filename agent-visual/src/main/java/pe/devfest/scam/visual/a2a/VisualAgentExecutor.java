package pe.devfest.scam.visual.a2a;

import java.util.Base64;
import java.util.List;
import java.util.Map;

import io.a2a.server.agentexecution.AgentExecutor;
import io.a2a.server.agentexecution.RequestContext;
import io.a2a.server.events.EventQueue;
import io.a2a.server.tasks.TaskUpdater;
import io.a2a.spec.FilePart;
import io.a2a.spec.FileWithBytes;
import io.a2a.spec.JSONRPCError;
import io.a2a.spec.Part;
import io.a2a.spec.TextPart;
import io.a2a.spec.UnsupportedOperationError;
import pe.devfest.scam.contracts.AgentIds;
import pe.devfest.scam.contracts.Json;
import pe.devfest.scam.contracts.VisualResponse;
import pe.devfest.scam.contracts.VisualRequest;
import pe.devfest.scam.visual.service.EvidenceExtractionUseCase;

/** Ejecutor A2A: traduce mensajes A2A al caso de uso y publica el resultado como artefacto. */
public class VisualAgentExecutor implements AgentExecutor {

    static final long MAX_IMAGE_BYTES = 8L * 1024 * 1024;

    private final EvidenceExtractionUseCase useCase;

    public VisualAgentExecutor(EvidenceExtractionUseCase useCase) {
        this.useCase = useCase;
    }

    @Override
    public void execute(RequestContext context, EventQueue eventQueue) throws JSONRPCError {
        TaskUpdater updater = new TaskUpdater(context, eventQueue);
        if (context.getTask() == null) {
            updater.submit();
        }
        updater.startWork();
        try {
            VisualRequest request = null;
            byte[] image = null;
            for (Part<?> part : context.getMessage().getParts()) {
                if (part instanceof TextPart text) {
                    request = Json.read(text.getText(), VisualRequest.class);
                } else if (part instanceof FilePart file && file.getFile() instanceof FileWithBytes bytes) {
                    image = Base64.getDecoder().decode(bytes.bytes());
                    if (image.length > MAX_IMAGE_BYTES) {
                        throw new IllegalArgumentException("La imagen supera el limite de 8 MB");
                    }
                }
            }
            if (request == null) {
                throw new IllegalArgumentException("Falta la parte de texto con el VisualRequest");
            }
            if (image == null && (request.textContent() == null || request.textContent().isBlank())) {
                throw new IllegalArgumentException("La evidencia no trae imagen ni texto");
            }
            VisualResponse extraction = useCase.extract(request, image);
            updater.addArtifact(List.of(new TextPart(Json.write(extraction))), "extraction", "extraction.json",
                    Map.of(AgentIds.META_CORRELATION, String.valueOf(request.evidenceId())));
            updater.complete();
        } catch (RuntimeException e) {
            updater.fail(updater.newAgentMessage(List.of(new TextPart("No se pudo analizar la evidencia: " + e.getMessage())), Map.of()));
        }
    }

    @Override
    public void cancel(RequestContext context, EventQueue eventQueue) throws JSONRPCError {
        throw new UnsupportedOperationError();
    }
}
