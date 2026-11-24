package pe.devfest.scam.auditor.config;

import io.a2a.server.agentexecution.AgentExecutor;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import pe.devfest.scam.auditor.a2a.AuditorAgentExecutor;
import pe.devfest.scam.auditor.service.AuditUseCase;

@ApplicationScoped
public class AuditorProducers {

    @Produces
    @jakarta.enterprise.context.ApplicationScoped
    public java.time.Clock clock() {
        return java.time.Clock.systemUTC();
    }

    @Produces
    public AgentExecutor agentExecutor(AuditUseCase useCase) {
        return new AuditorAgentExecutor(useCase);
    }
}
