package pe.devfest.scam.auditor.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.a2a.server.agentexecution.AgentExecutor;
import pe.devfest.scam.auditor.a2a.AuditorAgentExecutor;
import pe.devfest.scam.auditor.service.AuditUseCase;

@Configuration
public class AuditorConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    AgentExecutor agentExecutor(AuditUseCase useCase) {
        return new AuditorAgentExecutor(useCase);
    }
}
