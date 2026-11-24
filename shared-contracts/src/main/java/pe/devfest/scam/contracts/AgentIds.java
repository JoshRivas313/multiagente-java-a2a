package pe.devfest.scam.contracts;

/** Identificadores y habilidades publicadas en las Agent Cards. */
public final class AgentIds {
    public static final String VISUAL = "visual-agent";
    public static final String INVESTIGATOR = "investigator-agent";
    public static final String AUDITOR = "auditor-agent";

    public static final String SKILL_EXTRACT = "extract-evidence";
    public static final String SKILL_INVESTIGATE = "investigate-claims";
    public static final String SKILL_AUDIT = "audit-findings";

    /** Metadato A2A para correlacionar con el frontend. */
    public static final String META_CORRELATION = "correlationId";

    public static final String SRC_REGISTRY = "OFFICIAL_REGISTRY";
    public static final String SRC_ADVISORY = "ADVISORY_FEED";
    public static final String SRC_HEURISTICS = "LEXICAL_ANALYSIS";

    private AgentIds() {
    }
}
