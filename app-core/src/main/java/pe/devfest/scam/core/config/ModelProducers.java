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

    /**
     * Tope de tokens de salida. Sin limite, una generacion degenerada (bucle de repeticion) puede durar horas y bloquear a Ollama:
     * en una medicion real una sola llamada tardo 1 h 24 min. Las salidas legitimas (una decision JSON, un resumen) son cortas.
     */
    @ConfigProperty(name = "agent.model.max-tokens", defaultValue = "400")
    int fastMaxTokens;

    @ConfigProperty(name = "agent.extraction.max-tokens", defaultValue = "2048")
    int extractionMaxTokens;

    @Produces
    @FastModel
    @ApplicationScoped
    public ChatModel fastModel() {
        return build(0.1, fastTimeoutSeconds, fastMaxTokens);
    }

    @Produces
    @ExtractionModel
    @ApplicationScoped
    public ChatModel extractionModel() {
        return build(0.0, extractionTimeoutSeconds, extractionMaxTokens);
    }

    private ChatModel build(double temperature, long timeoutSeconds, int maxTokens) {
        return OllamaChatModel.builder()
                .baseUrl(baseUrl)
                .modelName(modelId)
                .temperature(temperature)
                .think(false)
                .numPredict(maxTokens)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .build();
    }
}
