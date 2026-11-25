package pe.devfest.scam.auditor.tools;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import pe.devfest.scam.auditor.model.AuditPolicy;
import pe.devfest.scam.auditor.model.AuditorPrompt;
import pe.devfest.scam.auditor.contract.AuditRequest;
import pe.devfest.scam.auditor.contract.Contradiction;
import pe.devfest.scam.auditor.contract.FindingDto;
import pe.devfest.scam.auditor.contract.VerificationRequestItem;
import pe.devfest.scam.auditor.react.ReactLoop.Observation;

/**
 * Herramientas Java reales del auditor, expuestas al ciclo ReAct. Ejecutan las MISMAS reglas deterministas que producen el
 * veredicto final ({@link AuditPolicy}); el modelo decide el orden y que verificaciones solicitar, no el resultado de las reglas.
 */
public class AuditToolbox {

    private final AuditRequest request;
    private final List<FindingDto> findings;
    private List<Contradiction> contradictions;
    private Map<String, VerificationRequestItem> required;
    private final Set<String> requested = new LinkedHashSet<>();

    public AuditToolbox(AuditRequest request) {
        this.request = request;
        this.findings = request.findings() == null ? List.of() : request.findings();
    }

    public boolean contradictionsDone() {
        return contradictions != null;
    }

    public boolean coverageDone() {
        return required != null;
    }

    /** Numero (1..n) de los hallazgos cuya verificacion adicional exigen las reglas y que aun no se solicitaron. */
    public List<String> pendingRequestAliases() {
        ensureCoverage();
        List<String> out = new java.util.ArrayList<>();
        for (int i = 0; i < findings.size(); i++) {
            String id = findings.get(i).claimId();
            if (required.containsKey(id) && !requested.contains(id)) {
                out.add(String.valueOf(i + 1));
            }
        }
        return out;
    }

    public Observation execute(String action, String target) {
        return switch (action) {
            case AuditorPrompt.CONTRADICTIONS -> checkContradictions();
            case AuditorPrompt.COVERAGE -> checkCoverage();
            case AuditorPrompt.REQUEST -> requestVerification(target);
            default -> new Observation("Herramienta desconocida: " + action, false);
        };
    }

    private Observation checkContradictions() {
        ensureContradictions();
        if (contradictions.isEmpty()) {
            return new Observation("Sin contradicciones entre las afirmaciones de las evidencias y los hallazgos verificados.", true);
        }
        StringBuilder sb = new StringBuilder(contradictions.size() + " contradiccion(es): ");
        contradictions.forEach(c -> sb.append(c.description()).append("; "));
        return new Observation(sb.toString(), true);
    }

    private Observation checkCoverage() {
        ensureCoverage();
        if (required.isEmpty()) {
            return new Observation("Todas las conclusiones cuentan con corroboracion suficiente o no admiten otra fuente.", true);
        }
        StringBuilder sb = new StringBuilder(required.size() + " hallazgo(s) necesitan verificacion adicional: ");
        for (int i = 0; i < findings.size(); i++) {
            VerificationRequestItem item = required.get(findings.get(i).claimId());
            if (item != null) {
                sb.append("hallazgo ").append(i + 1).append(" (").append(item.reason()).append("); ");
            }
        }
        return new Observation(sb.toString(), true);
    }

    private Observation requestVerification(String alias) {
        ensureCoverage();
        int idx;
        try {
            idx = Integer.parseInt(alias == null ? "" : alias.trim()) - 1;
        } catch (NumberFormatException e) {
            return new Observation("Indica el numero de un hallazgo de la lista.", false);
        }
        if (idx < 0 || idx >= findings.size()) {
            return new Observation("Hallazgo inexistente: usa un numero de la lista.", false);
        }
        String id = findings.get(idx).claimId();
        if (!required.containsKey(id)) {
            return new Observation("El hallazgo " + (idx + 1) + " no requiere verificacion adicional segun las reglas del auditor.", false);
        }
        requested.add(id);
        return new Observation("Verificacion adicional registrada para el hallazgo " + (idx + 1) + ": se pedira una segunda fuente independiente.", true);
    }

    private void ensureContradictions() {
        if (contradictions == null) {
            contradictions = AuditPolicy.detectContradictions(findings);
        }
    }

    private void ensureCoverage() {
        ensureContradictions();
        if (required == null) {
            required = new LinkedHashMap<>(AuditPolicy.verificationRequests(request, contradictions));
        }
    }
}
