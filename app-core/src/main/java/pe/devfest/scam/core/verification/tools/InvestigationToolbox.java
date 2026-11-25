package pe.devfest.scam.core.verification.tools;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import pe.devfest.scam.contracts.AgentIds;
import pe.devfest.scam.contracts.ClaimToInvestigate;
import pe.devfest.scam.contracts.ClaimType;
import pe.devfest.scam.contracts.SourceReference;
import pe.devfest.scam.contracts.VerificationRecord;
import pe.devfest.scam.core.verification.model.AdvisoryEntry;
import pe.devfest.scam.core.verification.model.HostAnalysis;
import pe.devfest.scam.core.verification.model.InvestigatorPrompt;
import pe.devfest.scam.core.verification.model.OrganizationRecord;
import pe.devfest.scam.react.ReactLoop.Observation;

/**
 * Herramientas Java reales del investigador, expuestas al ciclo ReAct por nombre. Los argumentos son SIEMPRE identificadores
 * de afirmaciones (nunca texto libre del modelo), de modo que una evidencia hostil no puede dirigir una herramienta.
 * Guarda el resultado de cada llamada por afirmacion; el servicio convierte esas observaciones en hallazgos con reglas Java.
 */
public class InvestigationToolbox {

    /** Estado de herramientas ejecutadas para una afirmacion. */
    public static final class ClaimState {
        public final ClaimToInvestigate claim;
        public ToolResult<HostAnalysis> host;
        public ToolResult<Optional<OrganizationRecord>> owner;
        public ToolResult<Boolean> senderOfficial;
        public ToolResult<Optional<AdvisoryEntry>> advisory;
        public boolean organizationChecked;
        public final List<VerificationRecord> records = new ArrayList<>();
        public final List<SourceReference> sources = new ArrayList<>();
        final Set<String> done = new LinkedHashSet<>();

        ClaimState(ClaimToInvestigate claim) {
            this.claim = claim;
        }
    }

    private final DomainInspectionTool domainTool;
    private final OfficialRegistryTool registryTool;
    private final AdvisoryFeedTool advisoryTool;
    private final boolean advisoryAllowed;
    private final List<String> organizationNames;
    private final Map<String, ClaimState> states = new LinkedHashMap<>();
    private ToolResult<List<OrganizationRecord>> organizations;

    public InvestigationToolbox(DomainInspectionTool domainTool, OfficialRegistryTool registryTool, AdvisoryFeedTool advisoryTool,
            List<ClaimToInvestigate> claims, List<ClaimToInvestigate> allClaimsForContext, boolean advisoryAllowed) {
        this.domainTool = domainTool;
        this.registryTool = registryTool;
        this.advisoryTool = advisoryTool;
        this.advisoryAllowed = advisoryAllowed;
        this.organizationNames = allClaimsForContext.stream().filter(c -> c.type() == ClaimType.ORGANIZATION && c.value() != null)
                .map(ClaimToInvestigate::value).distinct().toList();
        claims.forEach(c -> states.put(c.claimId(), new ClaimState(c)));
    }

    public ClaimState state(String claimId) {
        return states.get(claimId);
    }

    public boolean hasState(String claimId) {
        return states.containsKey(claimId);
    }

    /** Herramientas obligatorias para dar por verificada una afirmacion de ese tipo. */
    public List<String> required(ClaimToInvestigate claim) {
        List<String> tools = new ArrayList<>();
        switch (claim.type()) {
            case URL, OFFICIAL_ASSERTION -> {
                tools.add(InvestigatorPrompt.INSPECT);
                tools.add(InvestigatorPrompt.REGISTRY);
                if (advisoryAllowed) {
                    tools.add(InvestigatorPrompt.ADVISORY);
                }
            }
            case SENDER, ORGANIZATION -> tools.add(InvestigatorPrompt.REGISTRY);
            default -> {
            }
        }
        return tools;
    }

    public List<String> missing(String claimId) {
        ClaimState st = states.get(claimId);
        return required(st.claim).stream().filter(t -> !st.done.contains(t)).toList();
    }

    public ToolResult<List<OrganizationRecord>> organizations() {
        ensureOrganizations();
        return organizations;
    }

    /** Ejecuta la herramienta pedida sobre la afirmacion. Devuelve la observacion que el modelo vera en el siguiente turno. */
    public Observation execute(String action, String claimId) {
        ClaimState st = claimId == null ? null : states.get(claimId);
        if (st == null) {
            return new Observation("Afirmacion inexistente: indica el numero de una afirmacion de la lista.", false);
        }
        return switch (action) {
            case InvestigatorPrompt.INSPECT -> inspect(st);
            case InvestigatorPrompt.REGISTRY -> registry(st);
            case InvestigatorPrompt.ADVISORY -> advisory(st);
            default -> new Observation("Herramienta desconocida: " + action, false);
        };
    }

    private Observation inspect(ClaimState st) {
        if (st.claim.type() != ClaimType.URL && st.claim.type() != ClaimType.OFFICIAL_ASSERTION) {
            return new Observation("inspect_domain no aplica a afirmaciones de tipo " + st.claim.type(), false);
        }
        st.done.add(InvestigatorPrompt.INSPECT);
        st.host = domainTool.inspect(st.claim.value());
        st.records.add(st.host.record());
        if (!st.host.ok() || st.host.value().host().isBlank()) {
            return new Observation("No se pudo interpretar un host valido en el enlace.", false);
        }
        HostAnalysis h = st.host.value();
        if (st.claim.type() == ClaimType.URL) {
            st.sources.add(new SourceReference(AgentIds.SRC_HEURISTICS, "Analisis lexico local", String.join("; ", h.indicators())));
        }
        return new Observation(h.registrableDomain() + ": "
                + (h.indicators().isEmpty() ? "sin indicadores lexicales" : String.join("; ", h.indicators())), true);
    }

    private Observation registry(ClaimState st) {
        st.done.add(InvestigatorPrompt.REGISTRY);
        switch (st.claim.type()) {
            case URL, OFFICIAL_ASSERTION -> {
                if (st.host == null || !st.host.ok() || st.host.value().host().isBlank()) {
                    st.done.remove(InvestigatorPrompt.REGISTRY);
                    return new Observation("Primero ejecuta inspect_domain sobre esta afirmacion.", false);
                }
                st.owner = registryTool.ownerOfDomain(st.host.value().registrableDomain());
                st.records.add(st.owner.record());
                st.sources.add(new SourceReference(AgentIds.SRC_REGISTRY, registryTool.sourceName(), st.owner.record().outcome()));
                return new Observation(st.owner.record().outcome(), st.owner.ok());
            }
            case SENDER -> {
                ensureOrganizations();
                st.records.add(organizations.record());
                List<OrganizationRecord> known = organizations.ok() ? organizations.value() : List.of();
                st.senderOfficial = registryTool.isOfficialSender(st.claim.value(), known);
                st.records.add(st.senderOfficial.record());
                st.sources.add(new SourceReference(AgentIds.SRC_REGISTRY, registryTool.sourceName(), st.senderOfficial.record().outcome()));
                return new Observation((known.isEmpty() ? "Ninguna organizacion conocida en el contexto. " : "Organizaciones conocidas: "
                        + String.join(", ", known.stream().map(OrganizationRecord::name).toList()) + ". ") + st.senderOfficial.record().outcome(),
                        st.senderOfficial.ok());
            }
            case ORGANIZATION -> {
                ensureOrganizations();
                st.organizationChecked = true;
                st.records.add(organizations.record());
                st.sources.add(new SourceReference(AgentIds.SRC_REGISTRY, registryTool.sourceName(), organizations.record().outcome()));
                return new Observation(organizations.record().outcome(), organizations.ok());
            }
            default -> {
                return new Observation("check_registry no aplica a afirmaciones de tipo " + st.claim.type(), false);
            }
        }
    }

    private Observation advisory(ClaimState st) {
        if (st.claim.type() != ClaimType.URL && st.claim.type() != ClaimType.OFFICIAL_ASSERTION) {
            return new Observation("query_advisory no aplica a afirmaciones de tipo " + st.claim.type(), false);
        }
        if (!advisoryAllowed) {
            return new Observation("Fuente NO autorizada en esta ronda: la solicita el auditor cuando la conclusion necesita corroboracion.", false);
        }
        if (st.host == null || !st.host.ok() || st.host.value().host().isBlank()) {
            return new Observation("Primero ejecuta inspect_domain sobre esta afirmacion.", false);
        }
        st.done.add(InvestigatorPrompt.ADVISORY);
        st.advisory = advisoryTool.lookup(st.host.value().registrableDomain());
        st.records.add(st.advisory.record());
        st.sources.add(new SourceReference(AgentIds.SRC_ADVISORY, advisoryTool.sourceName(), st.advisory.record().outcome()));
        return new Observation(st.advisory.record().outcome(), st.advisory.ok());
    }

    private void ensureOrganizations() {
        if (organizations == null) {
            organizations = registryTool.organizationsNamed(organizationNames);
        }
    }
}
