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

    /**
     * Tope de tokens de salida. Sin limite, una generacion degenerada (bucle de repeticion) puede durar horas y bloquear a Ollama:
     * en una medicion real una sola llamada tardo 1 h 24 min. Una extraccion estructurada legitima cabe de sobra en 2048.
     */
    @ConfigProperty(name = "agent.model.max-tokens", defaultValue = "2048")
    int maxTokens;

    @Produces
    @FastModel
    @ApplicationScoped
    public ChatModel fastModel() {
        return OllamaChatModel.builder()
                .baseUrl(baseUrl)
                .modelName(modelId)
                .temperature(0.0)
                .think(false)
                .numPredict(maxTokens)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .build();
    }
}
