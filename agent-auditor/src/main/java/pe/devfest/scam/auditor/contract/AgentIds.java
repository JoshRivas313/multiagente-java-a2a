package pe.devfest.scam.auditor.contract;

/** Identificadores que Argos publica o consume. No conoce los ids de otros agentes: no los necesita. */
public final class AgentIds {
    public static final String AUDITOR = "auditor-agent";
    public static final String SKILL_AUDIT = "audit-findings";
    /** Metadato A2A para correlacionar la tarea con quien la pidio. */
    public static final String META_CORRELATION = "correlationId";
    /** Fuentes que Argos puede pedir que se consulten (el contrato las nombra, no las implementa). */
    public static final String SRC_ADVISORY = "ADVISORY_FEED";

    private AgentIds() {
    }
}
