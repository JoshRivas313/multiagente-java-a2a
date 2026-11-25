package pe.devfest.scam.auditor.contract;

public enum AuditVerdict {
    /** Las conclusiones estan sustentadas. */
    ACCEPTED,
    /** El auditor rechaza la conclusion actual y pide nuevas verificaciones. */
    NEEDS_MORE_EVIDENCE,
    /** Se alcanzo el limite de rondas con evidencia aun insuficiente. */
    INCONCLUSIVE
}
