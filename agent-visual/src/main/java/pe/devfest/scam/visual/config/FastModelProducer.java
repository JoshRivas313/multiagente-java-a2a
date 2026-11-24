package pe.devfest.scam.visual.config;

import java.time.Duration;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

/**
 * Construye el modelo con {@code OllamaChatModel} porque la extension de Quarkus no expone {@code think=false}. Gemma 4 piensa
 * por defecto: en CPU, una extraccion de imagen pasaba de ~6 s a ~60 s (687 tokens de razonamiento) con el mismo resultado.
 */
@ApplicationScoped
public class FastModelProducer {

    @ConfigProperty(name = "quarkus.langchain4j.ollama.base-url")
    String baseUrl;

    @ConfigProperty(name = "quarkus.langchain4j.ollama.chat-model.model-id")
    String modelId;

    @ConfigProperty(name = "agent.model.timeout-seconds", defaultValue = "600")
    long timeoutSeconds;

    @Produces
    @FastModel
    @ApplicationScoped
    public ChatModel fastModel() {
        return OllamaChatModel.builder()
                .baseUrl(baseUrl)
                .modelName(modelId)
                .temperature(0.0)
                .think(false)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .build();
    }
}
