package pe.devfest.scam.core.report.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import pe.devfest.scam.contracts.RiskLevel;
import pe.devfest.scam.core.investigation.model.Finding;
import pe.devfest.scam.core.investigation.model.Investigation;

/** Explica que cambio entre investigaciones (y entre rondas) y por que, a partir del historial persistido. */
public final class ChangeDetector {

    private ChangeDetector() {
    }

    public static List<String> detect(List<Investigation> investigations, List<Finding> history) {
        List<String> out = new ArrayList<>();
        if (investigations.isEmpty() || history.isEmpty()) {
            return out;
        }
        List<Investigation> ordered = investigations.stream().sorted(Comparator.comparing(Investigation::startedAt)).toList();
        Investigation latest = ordered.get(ordered.size() - 1);
        Investigation prev = ordered.size() >= 2 ? ordered.get(ordered.size() - 2) : null;
        Set<String> upToPrev = prev == null ? Set.of()
                : ordered.subList(0, ordered.size() - 1).stream().map(Investigation::id).collect(Collectors.toSet());

        if (prev != null && prev.overallRisk() != latest.overallRisk()
                && prev.overallRisk() != RiskLevel.UNKNOWN && latest.overallRisk() != RiskLevel.UNKNOWN) {
            out.add("El riesgo global cambio de " + prev.overallRisk() + " a " + latest.overallRisk() + ".");
        }
        Map<String, List<Finding>> byClaim = new LinkedHashMap<>();
        history.stream().sorted(Comparator.comparing(Finding::analyzedAt))
                .forEach(f -> byClaim.computeIfAbsent(f.claimId(), k -> new ArrayList<>()).add(f));
        for (List<Finding> versions : byClaim.values()) {
            Finding last = versions.get(versions.size() - 1);
            Finding before = versions.stream().filter(v -> upToPrev.contains(v.investigationId())).reduce((a, b) -> b).orElse(null);
            List<Finding> inLatest = versions.stream().filter(v -> v.investigationId().equals(latest.id())).toList();
            if (inLatest.isEmpty()) {
                continue;
            }
            if (before == null) {
                Finding first = inLatest.get(0);
                boolean changedInsideRun = inLatest.size() > 1 && first.status() != last.status();
                if (prev != null && changedInsideRun) {
                    out.add("Nueva afirmacion investigada: \"" + first.claim() + "\" paso de " + first.status() + " a " + last.status()
                            + " (riesgo " + last.risk() + ") al corroborarla con una segunda fuente. Motivo: " + last.explanation());
                } else if (prev != null) {
                    out.add("Nueva afirmacion investigada: \"" + first.claim() + "\" quedo " + last.status() + " (riesgo " + last.risk() + ").");
                } else if (changedInsideRun) {
                    out.add("\"" + last.claim() + "\" fue reverificada con una segunda fuente: de " + first.status() + " a " + last.status()
                            + ". Motivo: " + last.explanation());
                }
            } else if (before.status() != last.status() || before.risk() != last.risk()) {
                out.add("\"" + last.claim() + "\" cambio de " + before.status() + " (riesgo " + before.risk() + ") a " + last.status()
                        + " (riesgo " + last.risk() + "). Motivo: " + last.explanation());
            }
        }
        return out;
    }
}
