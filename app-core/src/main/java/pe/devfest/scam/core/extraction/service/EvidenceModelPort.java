package pe.devfest.scam.core.extraction.service;

/** Puerto hacia el modelo multimodal. La implementacion vive en {@code ai/impl}. */
public interface EvidenceModelPort {

    /** Analiza una imagen con el prompt dado y devuelve la respuesta JSON cruda del modelo. */
    String analyzeImage(String prompt, byte[] image, String mimeType);

    /** Analiza texto ya extraido (PDF o texto pegado). */
    String analyzeText(String prompt);

    String modelName();
}
