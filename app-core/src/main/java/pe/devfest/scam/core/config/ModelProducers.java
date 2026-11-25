package pe.devfest.scam.core.config;

import java.time.Duration;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

/**
 * Los dos modelos de Gemma que usa Rastro Core, construidos con {@code OllamaChatModel} porque la extension de Quarkus no expone
 * {@code think=false}. Antes cada agente tenia su propia copia de este productor.
 */
@ApplicationScoped
public class ModelProducers {

    @ConfigProperty(name = "quarkus.langchain4j.ollama.base-url")
    String baseUrl;

    @ConfigProperty(name = "quarkus.langchain4j.ollama.chat-model.model-id")
    String modelId;

    @ConfigProperty(name = "agent.model.timeout-seconds", defaultValue = "240")
    long fastTimeoutSeconds;

    @ConfigProperty(name = "agent.extraction.timeout-seconds", defaultValue = "600")
    long extractionTimeoutSeconds;

    @Produces
    @FastModel
    @ApplicationScoped
    public ChatModel fastModel() {
        return build(0.1, fastTimeoutSeconds);
    }

    @Produces
    @ExtractionModel
    @ApplicationScoped
    public ChatModel extractionModel() {
        return build(0.0, extractionTimeoutSeconds);
    }

    private ChatModel build(double temperature, long timeoutSeconds) {
        return OllamaChatModel.builder()
                .baseUrl(baseUrl)
                .modelName(modelId)
                .temperature(temperature)
                .think(false)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .build();
    }
}
