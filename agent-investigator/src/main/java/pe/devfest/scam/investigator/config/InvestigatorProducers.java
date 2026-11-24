package pe.devfest.scam.investigator.config;

import java.time.Clock;

import io.a2a.server.agentexecution.AgentExecutor;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import pe.devfest.scam.investigator.a2a.InvestigatorAgentExecutor;
import pe.devfest.scam.investigator.service.ClaimInvestigationUseCase;

@ApplicationScoped
public class InvestigatorProducers {

    @Produces
    @ApplicationScoped
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Produces
    public AgentExecutor agentExecutor(ClaimInvestigationUseCase useCase) {
        return new InvestigatorAgentExecutor(useCase);
    }
}
