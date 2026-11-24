package pe.devfest.scam.contracts;

/**
 * Afirmacion extraida de una evidencia.
 *
 * @param id    identificador estable dentro de la evidencia (ej. c1)
 * @param type  clasificacion
 * @param value valor normalizado (URL, dominio, remitente, organizacion); puede ser nulo en patrones de conducta
 * @param text  descripcion breve de la afirmacion
 * @param quote cita literal observada en la evidencia
 */
public record ExtractedClaim(String id, ClaimType type, String value, String text, String quote) {
}
