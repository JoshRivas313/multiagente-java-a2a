package pe.devfest.scam.visual.config;

import io.a2a.server.agentexecution.AgentExecutor;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import pe.devfest.scam.visual.a2a.VisualAgentExecutor;
import pe.devfest.scam.visual.service.EvidenceExtractionUseCase;

/** Cableado CDI: expone el ejecutor A2A que el servidor del SDK descubre. */
@ApplicationScoped
public class VisualAgentProducers {

    @Produces
    public AgentExecutor agentExecutor(EvidenceExtractionUseCase useCase) {
        return new VisualAgentExecutor(useCase);
    }
}
