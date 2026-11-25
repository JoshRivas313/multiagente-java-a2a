package pe.devfest.scam.investigator.config;

import java.time.Clock;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.a2a.server.agentexecution.AgentExecutor;
import pe.devfest.scam.investigator.a2a.InvestigatorAgentExecutor;
import pe.devfest.scam.investigator.service.ClaimInvestigationUseCase;

@Configuration
public class InvestigatorConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    AgentExecutor agentExecutor(ClaimInvestigationUseCase useCase) {
        return new InvestigatorAgentExecutor(useCase);
    }

    private static OllamaChatOptions.Builder base(String model, int maxTokens) {
        return OllamaChatOptions.builder().model(model).temperature(0.1).numPredict(maxTokens).disableThinking();
    }

    /**
     * Gemma (Ollama) con Spring AI: sin razonamiento previo (think=false; en CPU Gemma 4 piensa por defecto y eso triplica la latencia de
     * cada paso ReAct) y con tope de tokens de salida (una generacion degenerada llego a durar 1 h 24 min en una medicion real).
     */
    @Bean
    @Qualifier("fast")
    ChatClient fastChat(OllamaChatModel model, @Value("${spring.ai.ollama.chat.options.model}") String name,
            @Value("${agent.model.max-tokens:400}") int maxTokens) {
        return ChatClient.builder(model).defaultOptions(base(name, maxTokens)).build();
    }

    /** Respuesta en JSON: la decision de la siguiente accion ReAct. */
    @Bean
    @Qualifier("fastJson")
    ChatClient fastJsonChat(OllamaChatModel model, @Value("${spring.ai.ollama.chat.options.model}") String name,
            @Value("${agent.model.max-tokens:400}") int maxTokens) {
        return ChatClient.builder(model).defaultOptions(base(name, maxTokens).format("json")).build();
    }
}
