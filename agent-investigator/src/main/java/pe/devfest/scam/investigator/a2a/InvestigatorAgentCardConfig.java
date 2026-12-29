package pe.devfest.scam.investigator.a2a;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.a2a.spec.AgentCapabilities;
import io.a2a.spec.AgentCard;
import io.a2a.spec.AgentSkill;
import pe.devfest.scam.a2a.spring.A2aSupport;
import pe.devfest.scam.contracts.AgentIds;

@Configuration
public class InvestigatorAgentCardConfig {

    @Bean
    AgentCard agentCard(@Value("${agent.public-url}") String publicUrl) {
        return new AgentCard.Builder()
                .name("Agente investigador")
                .description("Verifica afirmaciones (enlaces, remitentes, organizaciones) con herramientas Java y fuentes autorizadas; distingue lo comprobado de lo no verificable.")
                .url(A2aSupport.rpcUrl(publicUrl))
                .version("1.0.0")
                .protocolVersion("0.3.0")
                .preferredTransport("JSONRPC")
                .capabilities(new AgentCapabilities.Builder().streaming(true).pushNotifications(false).stateTransitionHistory(false).build())
                .defaultInputModes(List.of("application/json"))
                .defaultOutputModes(List.of("application/json"))
                .skills(List.of(new AgentSkill.Builder()
                        .id(AgentIds.SKILL_INVESTIGATE)
                        .name("Investigar afirmaciones")
                        .description("Analiza dominios, remitentes y aserciones contra el registro oficial y el boletín de alertas.")
                        .tags(List.of("investigation", "domains", "verification"))
                        .examples(List.of("Verificar si bancoandino-validar.com es un canal oficial"))
                        .build()))
                .build();
    }
}
