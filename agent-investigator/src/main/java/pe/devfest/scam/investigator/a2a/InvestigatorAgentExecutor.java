package pe.devfest.scam.investigator.a2a;

import java.util.List;
import java.util.Map;

import io.a2a.server.agentexecution.AgentExecutor;
import io.a2a.server.agentexecution.RequestContext;
import io.a2a.server.events.EventQueue;
import io.a2a.server.tasks.TaskUpdater;
import io.a2a.spec.JSONRPCError;
import io.a2a.spec.Part;
import io.a2a.spec.TaskState;
import io.a2a.spec.TextPart;
import io.a2a.spec.UnsupportedOperationError;
import pe.devfest.scam.contracts.AgentIds;
import pe.devfest.scam.contracts.InvestigationRequest;
import pe.devfest.scam.contracts.InvestigationResponse;
import pe.devfest.scam.contracts.Json;
import pe.devfest.scam.investigator.service.ClaimInvestigationUseCase;

public class InvestigatorAgentExecutor implements AgentExecutor {

    private final ClaimInvestigationUseCase useCase;

    public InvestigatorAgentExecutor(ClaimInvestigationUseCase useCase) {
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
            InvestigationRequest request = null;
            for (Part<?> part : context.getMessage().getParts()) {
                if (part instanceof TextPart text) {
                    request = Json.read(text.getText(), InvestigationRequest.class);
                }
            }
            if (request == null) {
                throw new IllegalArgumentException("Falta la parte de texto con el InvestigationRequest");
            }
            // Cada paso ReAct (accion + observacion) se publica en vivo como estado WORKING de la tarea A2A.
            InvestigationResponse result = useCase.investigate(request, step -> updater.updateStatus(TaskState.WORKING,
                    updater.newAgentMessage(List.of(new TextPart(Json.write(step))), Map.of("kind", "react-step"))));
            updater.addArtifact(List.of(new TextPart(Json.write(result))), "investigation", "investigation.json",
                    Map.of(AgentIds.META_CORRELATION, request.caseId() + "#r" + request.round()));
            updater.complete();
        } catch (RuntimeException e) {
            updater.fail(updater.newAgentMessage(List.of(new TextPart("No se pudo investigar: " + e.getMessage())), Map.of()));
        }
    }

    @Override
    public void cancel(RequestContext context, EventQueue eventQueue) throws JSONRPCError {
        throw new UnsupportedOperationError();
    }
}
