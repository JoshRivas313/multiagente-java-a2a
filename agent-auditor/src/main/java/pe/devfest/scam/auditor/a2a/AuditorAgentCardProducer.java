package pe.devfest.scam.auditor.a2a;

import java.util.List;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import io.a2a.server.PublicAgentCard;
import io.a2a.spec.AgentCapabilities;
import io.a2a.spec.AgentCard;
import io.a2a.spec.AgentSkill;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import pe.devfest.scam.auditor.contract.AgentIds;

@ApplicationScoped
public class AuditorAgentCardProducer {

    @ConfigProperty(name = "agent.public-url")
    String publicUrl;

    @Produces
    @PublicAgentCard
    public AgentCard agentCard() {
        return new AgentCard.Builder()
                .name("Agente auditor")
                .description("Revisa las conclusiones de otros agentes, detecta contradicciones y evidencia insuficiente y solicita nuevas verificaciones.")
                .url(publicUrl)
                .version(pe.devfest.scam.auditor.model.AuditPolicy.AGENT_VERSION)
                .protocolVersion("0.3.0")
                .preferredTransport("JSONRPC")
                .capabilities(new AgentCapabilities.Builder().streaming(true).pushNotifications(false).stateTransitionHistory(false).build())
                .defaultInputModes(List.of("application/json"))
                .defaultOutputModes(List.of("application/json"))
                .skills(List.of(new AgentSkill.Builder()
                        .id(AgentIds.SKILL_AUDIT)
                        .name("Auditar hallazgos")
                        .description("Detecta contradicciones, exige corroboracion independiente y produce una valoracion sustentada.")
                        .tags(List.of("audit", "contradictions", "quality"))
                        .examples(List.of("Auditar los hallazgos de un caso de phishing bancario", "Contrato JSON: contracts/audit/v1 (audit-request / audit-response)"))
                        .build()))
                .build();
    }
}
