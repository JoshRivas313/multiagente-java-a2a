package pe.devfest.scam.visual.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.a2a.server.agentexecution.AgentExecutor;
import pe.devfest.scam.visual.a2a.VisualAgentExecutor;
import pe.devfest.scam.visual.service.EvidenceExtractionUseCase;

@Configuration
public class VisualConfig {

    @Bean
    AgentExecutor agentExecutor(EvidenceExtractionUseCase useCase) {
        return new VisualAgentExecutor(useCase);
    }

    /**
     * Gemma (Ollama) con Spring AI para la extraccion estructurada: sin razonamiento previo (think=false; en CPU una extraccion de imagen
     * pasaba de ~6 s a ~60 s con el mismo resultado) y con tope de tokens de salida (una generacion degenerada llego a durar 1 h 24 min).
     */
    @Bean
    @Qualifier("extraction")
    ChatClient extractionChat(OllamaChatModel model, @Value("${spring.ai.ollama.chat.options.model}") String name,
            @Value("${agent.model.max-tokens:2048}") int maxTokens) {
        var options = OllamaChatOptions.builder().model(name).temperature(0.0).numPredict(maxTokens).disableThinking().format("json");
        return ChatClient.builder(model).defaultOptions(options).build();
    }
}
