package pe.devfest.scam.investigator.config;

import java.time.Duration;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

/**
 * Construye el modelo con {@code OllamaChatModel} (langchain4j-ollama) porque la extension de Quarkus no expone
 * {@code think=false}. Gemma 4 piensa por defecto y en CPU eso triplica la latencia de cada paso ReAct.
 */
@ApplicationScoped
public class FastModelProducer {

    @ConfigProperty(name = "quarkus.langchain4j.ollama.base-url")
    String baseUrl;

    @ConfigProperty(name = "quarkus.langchain4j.ollama.chat-model.model-id")
    String modelId;

    @ConfigProperty(name = "agent.model.timeout-seconds", defaultValue = "240")
    long timeoutSeconds;

    @Produces
    @FastModel
    @ApplicationScoped
    public ChatModel fastModel() {
        return OllamaChatModel.builder()
                .baseUrl(baseUrl)
                .modelName(modelId)
                .temperature(0.1)
                .think(false)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .build();
    }
}
