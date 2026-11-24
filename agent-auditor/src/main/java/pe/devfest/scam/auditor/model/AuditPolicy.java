package pe.devfest.scam.auditor.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import pe.devfest.scam.contracts.AgentIds;
import pe.devfest.scam.contracts.AuditRequest;
import pe.devfest.scam.contracts.AuditVerdict;
import pe.devfest.scam.contracts.ClaimToInvestigate;
import pe.devfest.scam.contracts.ClaimType;
import pe.devfest.scam.contracts.Contradiction;
import pe.devfest.scam.contracts.FindingDto;
import pe.devfest.scam.contracts.RiskLevel;
import pe.devfest.scam.contracts.VerificationRequestItem;
import pe.devfest.scam.contracts.VerificationStatus;

/**
 * Reglas deterministas de auditoria. El modelo solo redacta la valoracion; el veredicto, las
 * contradicciones y las solicitudes de nuevas verificaciones las decide este codigo.
 */
public final class AuditPolicy {

    public record Outcome(AuditVerdict verdict, RiskLevel overallRisk, List<Contradiction> contradictions,
            List<VerificationRequestItem> requests, List<String> limitations) {
    }

    private static final Set<VerificationStatus> NOT_LEGIT = Set.of(VerificationStatus.REFUTED, VerificationStatus.SUSPICIOUS);

    private AuditPolicy() {
    }

    public static Outcome evaluate(AuditRequest req) {
        List<FindingDto> findings = req.findings() == null ? List.of() : req.findings();
        List<Contradiction> contradictions = detectContradictions(findings);
        Map<String, VerificationRequestItem> requests = verificationRequests(req, contradictions);

        AuditVerdict verdict;
        List<String> limitations = new ArrayList<>();
        if (!requests.isEmpty()) {
            verdict = req.round() >= req.maxRounds() ? AuditVerdict.INCONCLUSIVE : AuditVerdict.NEEDS_MORE_EVIDENCE;
            if (verdict == AuditVerdict.INCONCLUSIVE) {
                limitations.add("Se alcanzo el limite de " + req.maxRounds() + " rondas con evidencia aun insuficiente.");
            }
        } else if (!contradictions.isEmpty()) {
            verdict = AuditVerdict.INCONCLUSIVE;
            limitations.add("Persisten contradicciones sin una fuente adicional disponible para resolverlas.");
        } else {
            verdict = AuditVerdict.ACCEPTED;
        }
        limitations.add("Las fuentes (registro y boletin) son locales y controladas para la demostracion.");
        limitations.add("Ningun hallazgo constituye por si solo una determinacion legal de fraude.");

        RiskLevel risk = RiskLevel.UNKNOWN;
        for (FindingDto f : findings) {
            risk = RiskLevel.max(risk, f.risk());
        }
        return new Outcome(verdict, risk, contradictions, new ArrayList<>(requests.values()), limitations);
    }

    /** Verificaciones adicionales que exigen las reglas: contradicciones sin resolver y conclusiones con una sola categoria de fuente. */
    public static Map<String, VerificationRequestItem> verificationRequests(AuditRequest req, List<Contradiction> contradictions) {
        List<FindingDto> findings = req.findings() == null ? List.of() : req.findings();
        Map<String, VerificationRequestItem> requests = new LinkedHashMap<>();
        for (Contradiction c : contradictions) {
            for (String claimId : c.claimIds()) {
                FindingDto f = byClaim(findings, claimId);
                if (f != null && f.claimType() == ClaimType.OFFICIAL_ASSERTION && !advisoryConsulted(f)) {
                    requests.putIfAbsent(claimId, new VerificationRequestItem(claimOf(req, f),
                            "La evidencia afirma algo que contradice un hallazgo previo (" + c.description()
                                    + "). Se requiere una segunda fuente independiente.",
                            List.of(AgentIds.SRC_ADVISORY)));
                }
            }
        }
        for (FindingDto f : findings) {
            boolean linkLike = f.claimType() == ClaimType.URL || f.claimType() == ClaimType.OFFICIAL_ASSERTION;
            if (!linkLike || advisoryConsulted(f)) {
                continue;
            }
            boolean riskyConclusion = f.status() == VerificationStatus.SUSPICIOUS
                    && (f.risk() == RiskLevel.HIGH || f.risk() == RiskLevel.MEDIUM);
            boolean noSource = f.status() == VerificationStatus.UNVERIFIABLE;
            if (riskyConclusion || noSource) {
                requests.putIfAbsent(f.claimId(), new VerificationRequestItem(claimOf(req, f),
                        riskyConclusion
                                ? "La conclusion de riesgo " + f.risk() + " se apoya en una sola categoria de fuente (registro y analisis lexico). Falta corroboracion independiente."
                                : "No hay fuente que cubra esta afirmacion; se solicita consultar el boletin de alertas.",
                        List.of(AgentIds.SRC_ADVISORY)));
            }
        }
        return requests;
    }

    public static List<Contradiction> detectContradictions(List<FindingDto> findings) {
        List<Contradiction> out = new ArrayList<>();
        int n = 1;
        java.util.Set<String> reported = new java.util.HashSet<>();
        for (FindingDto assertion : findings) {
            if (assertion.claimType() != ClaimType.OFFICIAL_ASSERTION || assertion.status() == VerificationStatus.REFUTED
                    || assertion.status() == VerificationStatus.CONFIRMED) {
                continue;
            }
            // Una sola contradiccion por dominio: reune todos los hallazgos del mismo dominio que la desmienten.
            List<FindingDto> conflicting = findings.stream()
                    .filter(o -> o != assertion && o.claimType() == ClaimType.URL && NOT_LEGIT.contains(o.status()) && sameSubject(assertion, o))
                    .toList();
            if (conflicting.isEmpty() || !reported.add(String.valueOf(assertion.subject()).toLowerCase())) {
                continue;
            }
            FindingDto strongest = conflicting.stream()
                    .max(java.util.Comparator.comparing((FindingDto o) -> o.status() == VerificationStatus.REFUTED ? 1 : 0)).orElseThrow();
            List<String> ids = new ArrayList<>();
            ids.add(assertion.claimId());
            conflicting.forEach(o -> ids.add(o.claimId()));
            out.add(new Contradiction("k" + n++, assertion.subject(), ids,
                    "una evidencia afirma que " + assertion.subject() + " es oficial, pero otro hallazgo lo marca como "
                            + strongest.status() + " con riesgo " + strongest.risk()));
        }
        for (FindingDto a : findings) {
            for (FindingDto b : findings) {
                if (a.claimId().compareTo(b.claimId()) < 0 && a.claimType() == ClaimType.URL && b.claimType() == ClaimType.URL
                        && sameSubject(a, b) && a.status() == VerificationStatus.CONFIRMED && NOT_LEGIT.contains(b.status())) {
                    out.add(new Contradiction("k" + n++, a.subject(), List.of(a.claimId(), b.claimId()),
                            "el mismo dominio aparece confirmado y a la vez " + b.status()));
                }
            }
        }
        return out;
    }

    private static boolean sameSubject(FindingDto a, FindingDto b) {
        return a.subject() != null && a.subject().equalsIgnoreCase(b.subject());
    }

    private static boolean advisoryConsulted(FindingDto f) {
        return f.verifications() != null && f.verifications().stream().anyMatch(v -> v.tool() != null && v.tool().startsWith("AdvisoryFeedTool"));
    }

    private static FindingDto byClaim(List<FindingDto> findings, String claimId) {
        return findings.stream().filter(f -> f.claimId().equals(claimId)).findFirst().orElse(null);
    }

    private static ClaimToInvestigate claimOf(AuditRequest req, FindingDto f) {
        if (req.claims() != null) {
            for (ClaimToInvestigate c : req.claims()) {
                if (c.claimId().equals(f.claimId())) {
                    return c;
                }
            }
        }
        return new ClaimToInvestigate(f.claimId(), f.evidenceId(), f.claimType(), f.subject(), f.claim());
    }
}
