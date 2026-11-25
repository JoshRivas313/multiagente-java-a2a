package pe.devfest.scam.core.verification.model;

/** Alerta publicada por una fuente autorizada (boletin local de demostracion). */
public record AdvisoryEntry(String id, String indicator, String type, String summary, String reportedAt, String publisher) {
}
