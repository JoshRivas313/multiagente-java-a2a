package pe.devfest.scam.visual.a2a;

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
public class VisualAgentCardConfig {

    @Bean
    AgentCard agentCard(@Value("${agent.public-url}") String publicUrl) {
        return new AgentCard.Builder()
                .name("Agente visual")
                .description("Interpreta capturas y documentos con Gemma multimodal y devuelve afirmaciones, URLs y remitentes estructurados.")
                .url(A2aSupport.rpcUrl(publicUrl))
                .version("1.0.0")
                .protocolVersion("0.3.0")
                .preferredTransport("JSONRPC")
                .capabilities(new AgentCapabilities.Builder().streaming(true).pushNotifications(false).stateTransitionHistory(false).build())
                .defaultInputModes(List.of("text", "image/png", "image/jpeg"))
                .defaultOutputModes(List.of("application/json"))
                .skills(List.of(new AgentSkill.Builder()
                        .id(AgentIds.SKILL_EXTRACT)
                        .name("Extraer evidencia")
                        .description("Extrae texto, URLs, remitentes, organizaciones y afirmaciones de una imagen o texto.")
                        .tags(List.of("vision", "ocr", "evidence"))
                        .examples(List.of("Captura de un SMS bancario sospechoso"))
                        .build()))
                .build();
    }
}
