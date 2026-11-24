package pe.devfest.scam.core.report.dto;

import java.time.Instant;
import java.util.List;

import pe.devfest.scam.core.casefile.dto.CaseResponse;
import pe.devfest.scam.core.evidence.dto.EvidenceResponse;
import pe.devfest.scam.core.investigation.dto.AgentTaskResponse;
import pe.devfest.scam.core.investigation.dto.InvestigationResponse;
import pe.devfest.scam.core.report.model.CaseReport;
import pe.devfest.scam.core.report.model.ContradictionRecord;
import pe.devfest.scam.core.report.model.GraphEdge;
import pe.devfest.scam.core.report.model.GraphNode;

public record CaseReportResponse(CaseResponse caseFile, boolean running, InvestigationResponse latest, List<InvestigationResponse> investigations,
        List<EvidenceResponse> evidences, List<FindingResponse> findings, List<FindingResponse> history, List<AgentTaskResponse> tasks,
        List<ContradictionResponse> contradictions, List<String> changes, List<String> recommendations, GraphResponse graph) {

    public record ContradictionResponse(String id, String subject, String description, List<String> claimIds, Instant detectedAt, boolean resolved) {
        static ContradictionResponse from(ContradictionRecord c) {
            return new ContradictionResponse(c.id(), c.subject(), c.description(), c.claimIds(), c.detectedAt(), c.resolved());
        }
    }

    public record GraphResponse(List<GraphNode> nodes, List<GraphEdge> edges) {
    }

    public static CaseReportResponse from(CaseReport r) {
        return new CaseReportResponse(CaseResponse.from(r.caseFile()), r.running(), r.latest() == null ? null : InvestigationResponse.from(r.latest()),
                r.investigations().stream().map(InvestigationResponse::from).toList(),
                r.evidences().stream().map(EvidenceResponse::from).toList(),
                r.current().stream().map(FindingResponse::from).toList(),
                r.history().stream().map(FindingResponse::from).toList(),
                r.tasks().stream().map(AgentTaskResponse::from).toList(),
                r.contradictions().stream().map(ContradictionResponse::from).toList(),
                r.changes(), r.recommendations(), new GraphResponse(r.nodes(), r.edges()));
    }
}
