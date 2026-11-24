package pe.devfest.scam.contracts;

/**
 * Peticion al agente visual. Los bytes de una imagen viajan en un FilePart A2A;
 * el texto ya extraido (PDF o texto pegado) viaja aqui en {@code textContent}.
 */
public record VisualRequest(String caseId, String evidenceId, String fileName, String mimeType, String textContent) {
}
