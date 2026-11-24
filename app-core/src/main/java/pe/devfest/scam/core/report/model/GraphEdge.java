package pe.devfest.scam.core.report.model;

/** Arista del grafo. {@code kind}: contains | about | contradiction. */
public record GraphEdge(String id, String source, String target, String label, String kind) {
}
