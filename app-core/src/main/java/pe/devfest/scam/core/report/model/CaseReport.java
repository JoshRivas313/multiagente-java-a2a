package pe.devfest.scam.core.report.model;

import java.util.List;

import pe.devfest.scam.core.casefile.model.CaseFile;
import pe.devfest.scam.core.evidence.model.Evidence;
import pe.devfest.scam.core.investigation.model.AgentTask;
import pe.devfest.scam.core.investigation.model.Finding;
import pe.devfest.scam.core.investigation.model.Investigation;

/** Resultado consolidado de un caso: todo se deriva de datos persistidos por el flujo real. */
public record CaseReport(CaseFile caseFile, boolean running, List<Evidence> evidences, List<Investigation> investigations,
        Investigation latest, List<Finding> current, List<Finding> history, List<AgentTask> tasks,
        List<ContradictionRecord> contradictions, List<String> changes, List<String> recommendations,
        List<GraphNode> nodes, List<GraphEdge> edges) {
}
