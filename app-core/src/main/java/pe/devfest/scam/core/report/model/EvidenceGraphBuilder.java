package pe.devfest.scam.core.report.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import pe.devfest.scam.contracts.ClaimToInvestigate;
import pe.devfest.scam.contracts.ClaimType;
import pe.devfest.scam.core.evidence.model.Evidence;
import pe.devfest.scam.core.investigation.model.Finding;

/** Construye el grafo evidencia -> afirmacion -> sujeto (dominio/remitente/organizacion) y marca las contradicciones. */
public final class EvidenceGraphBuilder {

    public record Graph(List<GraphNode> nodes, List<GraphEdge> edges) {
    }

    private static final Set<ClaimType> SUBJECT_TYPES = Set.of(ClaimType.URL, ClaimType.OFFICIAL_ASSERTION, ClaimType.SENDER,
            ClaimType.ORGANIZATION);

    private EvidenceGraphBuilder() {
    }

    public static Graph build(List<Evidence> evidences, List<ClaimToInvestigate> claims, List<Finding> current,
            List<ContradictionRecord> contradictions) {
        Map<String, GraphNode> nodes = new LinkedHashMap<>();
        List<GraphEdge> edges = new ArrayList<>();
        Map<String, Finding> byClaim = new LinkedHashMap<>();
        current.forEach(f -> byClaim.put(f.claimId(), f));

        for (Evidence e : evidences) {
            nodes.put("ev:" + e.id(), new GraphNode("ev:" + e.id(), e.originalName(), "evidence", null, null, null));
        }
        for (ClaimToInvestigate c : claims) {
            Finding f = byClaim.get(c.claimId());
            String label = switch (c.type()) {
                case URL -> "Enlace: " + shorten(c.value());
                case SENDER -> "Remitente: " + shorten(c.value());
                case ORGANIZATION -> "Organizacion: " + shorten(c.value());
                case OFFICIAL_ASSERTION -> "Afirma oficial: " + shorten(c.value());
                case URGENCY -> "Urgencia";
                case CREDENTIAL_REQUEST -> "Pide credenciales";
                case PAYMENT_REQUEST -> "Pide pago";
                default -> shorten(c.text());
            };
            nodes.put("cl:" + c.claimId(), new GraphNode("cl:" + c.claimId(), label, "claim", f == null ? null : f.status().name(),
                    f == null ? null : f.risk().name(), f == null ? null : f.id()));
            edges.add(new GraphEdge("e-" + c.claimId(), "ev:" + c.evidenceId(), "cl:" + c.claimId(), "contiene", "contains"));
            Finding finding = f;
            if (SUBJECT_TYPES.contains(c.type()) && finding != null && finding.subject() != null && !finding.subject().isBlank()) {
                String sid = "sub:" + finding.subject().toLowerCase(Locale.ROOT);
                nodes.putIfAbsent(sid, new GraphNode(sid, finding.subject(), "subject", null, null, null));
                edges.add(new GraphEdge("s-" + c.claimId(), "cl:" + c.claimId(), sid, "se refiere a", "about"));
            }
        }
        int n = 1;
        for (ContradictionRecord k : contradictions) {
            if (k.claimIds().size() < 2 || !nodes.containsKey("cl:" + k.claimIds().get(0))) {
                continue;
            }
            // El primer identificador es la afirmacion de la evidencia; el resto son los hallazgos que la contradicen.
            for (String other : k.claimIds().subList(1, k.claimIds().size())) {
                if (nodes.containsKey("cl:" + other)) {
                    edges.add(new GraphEdge("k-" + n++, "cl:" + k.claimIds().get(0), "cl:" + other,
                            k.resolved() ? "contradiccion (resuelta)" : "contradiccion", "contradiction"));
                }
            }
        }
        return new Graph(new ArrayList<>(nodes.values()), edges);
    }

    private static String shorten(String s) {
        if (s == null) {
            return "";
        }
        return s.length() > 38 ? s.substring(0, 35) + "..." : s;
    }
}
