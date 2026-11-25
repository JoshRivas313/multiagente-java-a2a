package pe.devfest.scam.core.verification.service.impl;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import pe.devfest.scam.contracts.AgentIds;
import pe.devfest.scam.contracts.ClaimToInvestigate;
import pe.devfest.scam.contracts.ClaimType;
import pe.devfest.scam.contracts.FindingDto;
import pe.devfest.scam.contracts.InvestigationRequest;
import pe.devfest.scam.contracts.InvestigationResponse;
import pe.devfest.scam.contracts.ReactStep;
import pe.devfest.scam.contracts.RiskLevel;
import pe.devfest.scam.contracts.SourceReference;
import pe.devfest.scam.contracts.VerificationRecord;
import pe.devfest.scam.contracts.VerificationStatus;
import pe.devfest.scam.core.verification.model.AdvisoryEntry;
import pe.devfest.scam.core.verification.model.DomainAnalyzer;
import pe.devfest.scam.core.verification.model.DomainAnalyzer.Lookalike;
import pe.devfest.scam.core.verification.model.FindingPolicy;
import pe.devfest.scam.core.verification.model.HostAnalysis;
import pe.devfest.scam.core.verification.model.InvestigatorPrompt;
import pe.devfest.scam.core.verification.model.OrganizationRecord;
import pe.devfest.scam.core.verification.model.SummaryGuard;
import pe.devfest.scam.core.verification.model.Verdict;
import pe.devfest.scam.core.verification.service.ClaimInvestigationUseCase;
import pe.devfest.scam.core.verification.service.ReActPlannerPort;
import pe.devfest.scam.core.verification.service.StepListener;
import pe.devfest.scam.core.verification.service.SummaryModelPort;
import pe.devfest.scam.core.verification.tools.AdvisoryFeedTool;
import pe.devfest.scam.core.verification.tools.DomainInspectionTool;
import pe.devfest.scam.core.verification.tools.InvestigationToolbox;
import pe.devfest.scam.core.verification.tools.InvestigationToolbox.ClaimState;
import pe.devfest.scam.core.verification.tools.OfficialRegistryTool;
import pe.devfest.scam.react.ReactLoop;
import pe.devfest.scam.react.ReactLoop.Observation;

/**
 * Investigador con ciclo ReAct: Gemma elige la herramienta siguiente, Java la ejecuta de verdad y devuelve la observacion.
 * El estado de cada hallazgo (confirmado, refutado, sospechoso...) lo siguen decidiendo las reglas de {@link FindingPolicy}
 * sobre las observaciones reales. Si el modelo no pide una verificacion obligatoria, Java la completa y lo registra
 * como paso de origen GUARD; asi ninguna afirmacion queda sin verificar y el origen de cada accion es auditable.
 */
@ApplicationScoped
public class ClaimInvestigationService implements ClaimInvestigationUseCase {

    static final int MAX_CLAIMS = 50;

    private final DomainInspectionTool domainTool;
    private final OfficialRegistryTool registryTool;
    private final AdvisoryFeedTool advisoryTool;
    private final SummaryModelPort summaryModel;
    private final ReActPlannerPort planner;
    private final Clock clock;
    private final int maxSteps;

    @Inject
    public ClaimInvestigationService(DomainInspectionTool domainTool, OfficialRegistryTool registryTool, AdvisoryFeedTool advisoryTool,
            SummaryModelPort summaryModel, ReActPlannerPort planner, Clock clock,
            @ConfigProperty(name = "agent.react.max-steps", defaultValue = "10") int maxSteps) {
        this.domainTool = domainTool;
        this.registryTool = registryTool;
        this.advisoryTool = advisoryTool;
        this.summaryModel = summaryModel;
        this.planner = planner;
        this.clock = clock;
        this.maxSteps = maxSteps;
    }

    @Override
    public InvestigationResponse investigate(InvestigationRequest request, StepListener listener) {
        if (request.claims() == null || request.claims().isEmpty()) {
            throw new IllegalArgumentException("No hay afirmaciones para investigar");
        }
        if (request.claims().size() > MAX_CLAIMS) {
            throw new IllegalArgumentException("Demasiadas afirmaciones (maximo " + MAX_CLAIMS + ")");
        }
        boolean advisory = request.round() > 1
                || (request.requestedSources() != null && request.requestedSources().contains(AgentIds.SRC_ADVISORY));
        List<ClaimToInvestigate> all = new ArrayList<>(request.claims());
        if (request.contextClaims() != null) {
            all.addAll(request.contextClaims());
        }
        InvestigationToolbox box = new InvestigationToolbox(domainTool, registryTool, advisoryTool, request.claims(), all, advisory);

        // Afirmaciones que requieren herramientas, numeradas 1..n para el modelo (nunca ve identificadores internos).
        Map<String, ClaimToInvestigate> byAlias = new LinkedHashMap<>();
        for (ClaimToInvestigate c : request.claims()) {
            if (!box.required(c).isEmpty()) {
                byAlias.put(String.valueOf(byAlias.size() + 1), c);
            }
        }
        List<InvestigatorPrompt.PromptClaim> promptClaims = byAlias.entrySet().stream()
                .map(e -> new InvestigatorPrompt.PromptClaim(e.getKey(), e.getValue().type().name(), e.getValue().value(), box.required(e.getValue()))).toList();

        List<ReactStep> steps = new ArrayList<>();
        StepListener sink = step -> {
            steps.add(step);
            listener.onStep(step);
        };
        String modelSummary = null;
        if (!byAlias.isEmpty()) {
            ReactLoop.Outcome outcome = ReactLoop.run(AgentIds.INVESTIGATOR, maxSteps,
                    history -> planner.decide(InvestigatorPrompt.build(promptClaims, history, advisory, maxSteps - history.size())),
                    (action, target) -> {
                        ClaimToInvestigate c = byAlias.get(target);
                        return c == null ? new Observation("Afirmacion inexistente: usa un numero de la lista.", false)
                                : box.execute(action, c.claimId());
                    }, clock, sink::onStep);
            modelSummary = outcome.summary();
            // Verificaciones obligatorias que el modelo no pidio: las completa Java y quedan marcadas como GUARD.
            for (Map.Entry<String, ClaimToInvestigate> e : byAlias.entrySet()) {
                for (String tool : box.missing(e.getValue().claimId())) {
                    ReactStep step = ReactLoop.perform(AgentIds.INVESTIGATOR, steps.size() + 1,
                            "Completar la verificacion obligatoria de la afirmacion " + e.getKey(), tool, e.getKey(),
                            ReactStep.ORIGIN_GUARD, (a, t) -> box.execute(a, e.getValue().claimId()), clock);
                    sink.onStep(step);
                }
            }
        }

        Set<String> categories = new LinkedHashSet<>(List.of(AgentIds.SRC_HEURISTICS, AgentIds.SRC_REGISTRY));
        if (advisory) {
            categories.add(AgentIds.SRC_ADVISORY);
        }
        List<FindingDto> findings = new ArrayList<>();
        for (ClaimToInvestigate claim : request.claims()) {
            ClaimState st = box.state(claim.claimId());
            findings.add(switch (claim.type()) {
                case URL -> urlFinding(st, advisory);
                case SENDER -> senderFinding(st, box);
                case ORGANIZATION -> organizationFinding(st, box);
                case OFFICIAL_ASSERTION -> assertionFinding(st, all, advisory);
                case URGENCY, CREDENTIAL_REQUEST, PAYMENT_REQUEST -> patternFinding(claim);
                default -> finding(claim, claim.type().name(), claim.text(), FindingPolicy.unsupported(claim.type()), List.of(), List.of());
            });
        }
        return new InvestigationResponse(request.caseId(), request.round(), findings, new ArrayList<>(categories), summarize(findings, modelSummary));
    }

    private FindingDto urlFinding(ClaimState st, boolean advisoryAllowed) {
        ClaimToInvestigate claim = st.claim;
        if (st.host == null || !st.host.ok() || st.host.value().host().isBlank()) {
            return finding(claim, claim.value(), "Legitimidad del enlace " + claim.value(), FindingPolicy.unsupported(ClaimType.URL),
                    st.sources, st.records);
        }
        HostAnalysis h = st.host.value();
        Optional<OrganizationRecord> owner = st.owner != null && st.owner.ok() ? st.owner.value() : Optional.empty();
        Optional<AdvisoryEntry> hit = st.advisory != null && st.advisory.ok() ? st.advisory.value() : Optional.empty();
        Lookalike look = DomainAnalyzer.lookalike(h, officialDomains());
        Verdict v = FindingPolicy.url(h, owner, look, hit, st.advisory != null);
        return finding(claim, h.registrableDomain(), "Legitimidad del enlace " + claim.value(), v, st.sources, st.records);
    }

    private FindingDto senderFinding(ClaimState st, InvestigationToolbox box) {
        List<OrganizationRecord> known = box.organizations().ok() ? box.organizations().value() : List.of();
        boolean official = st.senderOfficial != null && st.senderOfficial.ok() && Boolean.TRUE.equals(st.senderOfficial.value());
        Verdict v = FindingPolicy.sender(st.claim.value(), known, official);
        return finding(st.claim, st.claim.value(), "El remitente " + st.claim.value() + " es un canal oficial", v, st.sources, st.records);
    }

    private FindingDto organizationFinding(ClaimState st, InvestigationToolbox box) {
        List<OrganizationRecord> known = box.organizations().ok() ? box.organizations().value() : List.of();
        List<OrganizationRecord> match = known.stream().filter(o -> o.matchesName(st.claim.value())).toList();
        Verdict v;
        if (match.isEmpty()) {
            v = new Verdict(VerificationStatus.UNVERIFIABLE, RiskLevel.UNKNOWN,
                    "La organizacion \"" + st.claim.value() + "\" no figura en el registro local.",
                    List.of("No hay fuente que permita contrastar a esta organizacion."));
        } else {
            OrganizationRecord o = match.get(0);
            v = new Verdict(VerificationStatus.UNVERIFIABLE, RiskLevel.UNKNOWN,
                    o.name() + " existe en el registro. Sus canales oficiales son: dominios " + o.officialDomains()
                            + " y remitentes " + o.officialSenders() + ". El registro no prueba que ESTE mensaje provenga de la organizacion.",
                    List.of("Quien envia el mensaje debe contrastarse con los hallazgos de enlace y remitente."));
        }
        return finding(st.claim, st.claim.value(), "El mensaje proviene de " + st.claim.value(), v, st.sources, st.records);
    }

    private FindingDto assertionFinding(ClaimState st, List<ClaimToInvestigate> all, boolean advisoryAllowed) {
        ClaimToInvestigate claim = st.claim;
        if (st.host == null || !st.host.ok() || st.host.value().host().isBlank()) {
            return finding(claim, claim.value(), claim.text(), FindingPolicy.unsupported(ClaimType.OFFICIAL_ASSERTION), st.sources, st.records);
        }
        HostAnalysis h = st.host.value();
        boolean circular = all.stream().anyMatch(c -> c.type() == ClaimType.URL && c != claim && c.value() != null
                && claim.evidenceId() != null && claim.evidenceId().equals(c.evidenceId())
                && DomainAnalyzer.analyze(c.value()).registrableDomain().equalsIgnoreCase(h.registrableDomain()));
        List<VerificationRecord> records = new ArrayList<>(st.records);
        records.add(new VerificationRecord("ProvenanceCheck", h.registrableDomain(),
                circular ? "El comunicado se aloja en el mismo dominio que afirma ser oficial" : "La fuente del comunicado es otra",
                true, null, clock.instant()));
        Optional<OrganizationRecord> owner = st.owner != null && st.owner.ok() ? st.owner.value() : Optional.empty();
        Optional<AdvisoryEntry> hit = st.advisory != null && st.advisory.ok() ? st.advisory.value() : Optional.empty();
        Verdict v = FindingPolicy.officialAssertion(h, owner, hit, circular, st.advisory != null);
        return finding(claim, h.registrableDomain(), claim.text(), v, st.sources, records);
    }

    private FindingDto patternFinding(ClaimToInvestigate claim) {
        return finding(claim, claim.type().name(), claim.text(), FindingPolicy.pattern(claim.type()),
                List.of(new SourceReference(AgentIds.SRC_HEURISTICS, "Reglas locales de patrones de conducta", claim.type().name())),
                List.of(new VerificationRecord("PatternRule", claim.type().name(), "Patron presente en el texto", true, null, clock.instant())));
    }

    private FindingDto finding(ClaimToInvestigate claim, String subject, String claimText, Verdict v,
            List<SourceReference> sources, List<VerificationRecord> records) {
        return new FindingDto(claim.claimId(), claim.evidenceId(), claim.type(), subject, claimText, v.status(), v.risk(),
                List.copyOf(sources), AgentIds.INVESTIGATOR, clock.instant(), v.explanation(), v.limitations(), List.copyOf(records));
    }

    private List<String> officialDomains() {
        return registryTool.allOrganizations().stream().flatMap(o -> o.officialDomains().stream()).toList();
    }

    private String summarize(List<FindingDto> findings, String modelSummary) {
        StringBuilder facts = new StringBuilder();
        for (FindingDto f : findings) {
            facts.append("- ").append(f.claim()).append(" => ").append(f.status()).append(" (riesgo ").append(f.risk()).append("): ")
                    .append(f.explanation()).append('\n');
        }
        if (modelSummary != null && SummaryGuard.acceptable(modelSummary, facts.toString())) {
            return modelSummary.trim();
        }
        Optional<String> modelText = summaryModel.summarize(facts.toString());
        if (modelText.isPresent() && SummaryGuard.acceptable(modelText.get(), facts.toString())) {
            return modelText.get().trim();
        }
        long suspicious = findings.stream().filter(f -> f.status() == VerificationStatus.SUSPICIOUS).count();
        long refuted = findings.stream().filter(f -> f.status() == VerificationStatus.REFUTED).count();
        long confirmed = findings.stream().filter(f -> f.status() == VerificationStatus.CONFIRMED).count();
        long unverifiable = findings.stream().filter(f -> f.status() == VerificationStatus.UNVERIFIABLE).count();
        RiskLevel max = findings.stream().map(FindingDto::risk).reduce(RiskLevel.UNKNOWN, RiskLevel::max);
        return String.format(Locale.ROOT, "Se verificaron %d afirmaciones: %d confirmadas, %d refutadas, %d sospechosas y %d no verificables. Riesgo maximo observado: %s.",
                findings.size(), confirmed, refuted, suspicious, unverifiable, max);
    }
}
