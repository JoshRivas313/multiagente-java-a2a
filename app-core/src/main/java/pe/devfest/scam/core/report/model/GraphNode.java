package pe.devfest.scam.core.report.model;

/** Nodo del grafo de evidencias. {@code type}: evidence | claim | subject. */
public record GraphNode(String id, String label, String type, String status, String risk, String findingId) {
}
