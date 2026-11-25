package pe.devfest.scam.core.investigation.service.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import pe.devfest.scam.contracts.AgentIds;
import pe.devfest.scam.contracts.AuditRequest;
import pe.devfest.scam.contracts.AuditResponse;
import pe.devfest.scam.contracts.InvestigationRequest;
import pe.devfest.scam.contracts.InvestigationResponse;
import pe.devfest.scam.contracts.Json;
import pe.devfest.scam.contracts.VisualRequest;
import pe.devfest.scam.contracts.VisualResponse;
import pe.devfest.scam.core.extraction.service.EvidenceExtractionUseCase;
import pe.devfest.scam.core.investigation.service.AgentGateway;
import pe.devfest.scam.core.investigation.service.RemoteAgentGateway;
import pe.devfest.scam.core.verification.service.ClaimInvestigationUseCase;

/**
 * Gateway de Rastro Core: la extraccion (Lumen) y la investigacion (Nexo) son capacidades INTERNAS que se invocan en proceso;
 * solo la auditoria (Argos) cruza una frontera real y se delega por A2A. Las llamadas internas se reportan con las mismas observaciones de ciclo de vida
 * que una tarea remota, pero con transporte "LOCAL": nunca se presentan como delegaciones A2A.
 */
@ApplicationScoped
public class HybridAgentGateway implements AgentGateway {

    public static final String LOCAL = "LOCAL";

    private final EvidenceExtractionUseCase extraction;
    private final ClaimInvestigationUseCase investigation;
    private final RemoteAgentGateway remote;

    @Inject
    public HybridAgentGateway(EvidenceExtractionUseCase extraction, ClaimInvestigationUseCase investigation, RemoteAgentGateway remote) {
        this.extraction = extraction;
        this.investigation = investigation;
        this.remote = remote;
    }

    private boolean isLocal(String agentId) {
        return AgentIds.VISUAL.equals(agentId) || AgentIds.INVESTIGATOR.equals(agentId);
    }

    @Override
    public String transportOf(String agentId) {
        return isLocal(agentId) ? LOCAL : "A2A";
    }

    @Override
    public List<AgentStatus> discover() {
        List<AgentStatus> out = new ArrayList<>();
        for (String id : List.of(AgentIds.VISUAL, AgentIds.INVESTIGATOR, AgentIds.AUDITOR)) {
            out.add(isLocal(id) ? localStatus(id) : remote.status(id));
        }
        return out;
    }

    private static AgentStatus localStatus(String id) {
        boolean visual = AgentIds.VISUAL.equals(id);
        return new AgentStatus(id, visual ? "Extraccion de evidencias (interna)" : "Investigador (interno)", null, true,
                visual ? "Capacidad interna de Rastro Core: Gemma multimodal extrae afirmaciones, enlaces y remitentes."
                        : "Capacidad interna de Rastro Core: Gemma elige herramientas Java y Java verifica con reglas deterministas.",
                List.of(visual ? AgentIds.SKILL_EXTRACT : AgentIds.SKILL_INVESTIGATE), null, null, LOCAL);
    }

    @Override
    public VisualResponse extract(AgentCall call, VisualRequest request, byte[] image) {
        return runLocal(AgentIds.VISUAL, call, () -> extraction.extract(request, image));
    }

    @Override
    public InvestigationResponse investigate(AgentCall call, InvestigationRequest request) {
        return runLocal(AgentIds.INVESTIGATOR, call, () -> investigation.investigate(request,
                step -> call.observer().accept(new TaskObservation(AgentIds.INVESTIGATOR, null, null, "WORKING", Json.write(step)))));
    }

    @Override
    public AuditResponse audit(AgentCall call, AuditRequest request) {
        return remote.audit(call, request);
    }

    /** Ejecuta una capacidad interna emitiendo SUBMITTED, WORKING y el estado final como lo haria una tarea remota. */
    private <T> T runLocal(String agentId, AgentCall call, Supplier<T> work) {
        call.observer().accept(new TaskObservation(agentId, null, null, "SUBMITTED", null));
        call.observer().accept(new TaskObservation(agentId, null, null, "WORKING", null));
        try {
            T result = work.get();
            call.observer().accept(new TaskObservation(agentId, null, null, "COMPLETED", null));
            return result;
        } catch (RuntimeException e) {
            call.observer().accept(new TaskObservation(agentId, null, null, "FAILED", null));
            throw new AgentTaskFailedException(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
    }
}
