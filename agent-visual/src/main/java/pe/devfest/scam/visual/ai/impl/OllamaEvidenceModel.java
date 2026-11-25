package pe.devfest.scam.visual.ai.impl;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeTypeUtils;

import pe.devfest.scam.visual.service.EvidenceModelPort;
import pe.devfest.scam.visual.service.ExtractionException;

/** Adaptador de Gemma (via Ollama con Spring AI, think=false) para la extraccion estructurada de evidencias. */
@Component
public class OllamaEvidenceModel implements EvidenceModelPort {

    private final ChatClient chat;
    private final String modelId;

    public OllamaEvidenceModel(@Qualifier("extraction") ChatClient chat, @Value("${spring.ai.ollama.chat.options.model}") String modelId) {
        this.chat = chat;
        this.modelId = modelId;
    }

    @Override
    public String analyzeImage(String prompt, byte[] image, String mimeType) {
        return call(() -> chat.prompt()
                .user(u -> u.text(prompt).media(MimeTypeUtils.parseMimeType(mimeType), new ByteArrayResource(image)))
                .call().content());
    }

    @Override
    public String analyzeText(String prompt) {
        return call(() -> chat.prompt().user(prompt).call().content());
    }

    @Override
    public String modelName() {
        return modelId;
    }

    private String call(java.util.function.Supplier<String> inference) {
        try {
            return inference.get();
        } catch (RuntimeException e) {
            throw new ExtractionException("Fallo la inferencia con el modelo local: " + e.getMessage(), e);
        }
    }
}
