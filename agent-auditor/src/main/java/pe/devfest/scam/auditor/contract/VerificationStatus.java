package pe.devfest.scam.auditor.contract;

/** Estado de verificacion de una afirmacion. Nunca implica fraude categorico por si solo. */
public enum VerificationStatus {
    /** Respaldada por una fuente autorizada. */
    CONFIRMED,
    /** Contradicha por una fuente autorizada. */
    REFUTED,
    /** Hay indicadores de riesgo pero no una fuente concluyente. */
    SUSPICIOUS,
    /** No existe fuente autorizada para comprobarla. */
    UNVERIFIABLE
}
