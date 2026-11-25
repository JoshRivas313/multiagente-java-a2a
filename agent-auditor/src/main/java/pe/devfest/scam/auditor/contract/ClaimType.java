package pe.devfest.scam.auditor.contract;

/** Tipos de afirmacion que el agente visual puede extraer de una evidencia. */
public enum ClaimType {
    URL,
    SENDER,
    ORGANIZATION,
    URGENCY,
    CREDENTIAL_REQUEST,
    PAYMENT_REQUEST,
    /** La evidencia afirma que algo (dominio, canal) es oficial. */
    OFFICIAL_ASSERTION,
    OTHER
}
