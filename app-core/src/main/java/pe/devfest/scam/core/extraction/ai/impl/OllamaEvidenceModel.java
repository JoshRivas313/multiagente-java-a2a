package pe.devfest.scam.core.extraction.ai.impl;

import java.util.Base64;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ResponseFormat;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import pe.devfest.scam.core.config.ExtractionModel;
import pe.devfest.scam.core.extraction.service.EvidenceModelPort;
import pe.devfest.scam.core.extraction.model.ExtractionException;

/** Adaptador de Gemma (via Ollama, think=false) para la extraccion estructurada de evidencias. */
@ApplicationScoped
public class OllamaEvidenceModel implements EvidenceModelPort {

    private final ChatModel chatModel;
    private final String modelId;

    @Inject
    public OllamaEvidenceModel(@ExtractionModel ChatModel chatModel,
            @ConfigProperty(name = "quarkus.langchain4j.ollama.chat-model.model-id") String modelId) {
        this.chatModel = chatModel;
        this.modelId = modelId;
    }

    @Override
    public String analyzeImage(String prompt, byte[] image, String mimeType) {
        UserMessage message = UserMessage.from(
                TextContent.from(prompt),
                ImageContent.from(Base64.getEncoder().encodeToString(image), mimeType));
        return call(message);
    }

    @Override
    public String analyzeText(String prompt) {
        return call(UserMessage.from(prompt));
    }

    @Override
    public String modelName() {
        return modelId;
    }

    private String call(UserMessage message) {
        try {
            ChatRequest request = ChatRequest.builder()
                    .messages(message)
                    .responseFormat(ResponseFormat.JSON)
                    .build();
            return chatModel.chat(request).aiMessage().text();
        } catch (RuntimeException e) {
            throw new ExtractionException("Fallo la inferencia con el modelo local: " + e.getMessage(), e);
        }
    }
}
