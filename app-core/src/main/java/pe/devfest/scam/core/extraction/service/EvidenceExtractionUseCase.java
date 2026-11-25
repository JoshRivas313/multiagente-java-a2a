package pe.devfest.scam.core.extraction.service;

import pe.devfest.scam.contracts.VisualResponse;
import pe.devfest.scam.contracts.VisualRequest;

/** Caso de uso del agente visual. */
public interface EvidenceExtractionUseCase {

    /**
     * @param image bytes de la imagen, o {@code null} si la evidencia ya es texto
     * @throws ExtractionException si el modelo no entrega un resultado utilizable
     */
    VisualResponse extract(VisualRequest request, byte[] image);
}
