package pe.devfest.scam.investigator.a2a;

import java.util.List;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import io.a2a.server.PublicAgentCard;
import io.a2a.spec.AgentCapabilities;
import io.a2a.spec.AgentCard;
import io.a2a.spec.AgentSkill;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import pe.devfest.scam.contracts.AgentIds;

@ApplicationScoped
public class InvestigatorAgentCardProducer {

    @ConfigProperty(name = "agent.public-url")
    String publicUrl;

    @Produces
    @PublicAgentCard
    public AgentCard agentCard() {
        return new AgentCard.Builder()
                .name("Agente investigador")
                .description("Verifica afirmaciones (enlaces, remitentes, organizaciones) con herramientas Java y fuentes autorizadas; distingue lo comprobado de lo no verificable.")
                .url(publicUrl)
                .version("1.0.0")
                .protocolVersion("0.3.0")
                .preferredTransport("JSONRPC")
                .capabilities(new AgentCapabilities.Builder().streaming(true).pushNotifications(false).stateTransitionHistory(false).build())
                .defaultInputModes(List.of("application/json"))
                .defaultOutputModes(List.of("application/json"))
                .skills(List.of(new AgentSkill.Builder()
                        .id(AgentIds.SKILL_INVESTIGATE)
                        .name("Investigar afirmaciones")
                        .description("Analiza dominios, remitentes y aserciones contra el registro oficial y el boletin de alertas.")
                        .tags(List.of("investigation", "domains", "verification"))
                        .examples(List.of("Verificar si bancoandino-validar.com es un canal oficial"))
                        .build()))
                .build();
    }
}
