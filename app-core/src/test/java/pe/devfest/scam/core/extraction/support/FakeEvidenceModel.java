package pe.devfest.scam.core.extraction.support;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Alternative;
import jakarta.inject.Singleton;
import pe.devfest.scam.core.extraction.service.EvidenceModelPort;
import pe.devfest.scam.core.extraction.model.ExtractionException;

/** Sustituye a Gemma SOLO en las pruebas del servidor A2A; la inferencia real se valida con el script e2e. */
@Alternative
@Priority(1)
@Singleton
public class FakeEvidenceModel implements EvidenceModelPort {

    public volatile String answer = "{\"extractedText\":\"BANCO ANDINO valide en https://bancoandino-validar.com/acceso\","
            + "\"urls\":[\"https://bancoandino-validar.com/acceso\"],\"senders\":[\"+51 912 345 678\"],\"organizations\":[\"BANCO ANDINO\"]}";
    public volatile boolean fail;
    public volatile int imageBytesSeen = -1;

    @Override
    public String analyzeImage(String prompt, byte[] image, String mimeType) {
        imageBytesSeen = image.length;
        if (fail) {
            throw new ExtractionException("Fallo la inferencia con el modelo local: simulado");
        }
        return answer;
    }

    @Override
    public String analyzeText(String prompt) {
        if (fail) {
            throw new ExtractionException("Fallo la inferencia con el modelo local: simulado");
        }
        return answer;
    }

    @Override
    public String modelName() {
        return "fake-gemma";
    }
}
