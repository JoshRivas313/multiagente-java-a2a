package pe.devfest.scam.core.report.service.impl;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.JsonNode;

import pe.devfest.scam.contracts.ClaimToInvestigate;
import pe.devfest.scam.contracts.ExtractedClaim;
import pe.devfest.scam.contracts.Json;
import pe.devfest.scam.contracts.VisualResponse;
import pe.devfest.scam.core.casefile.service.CaseFileService;
import pe.devfest.scam.core.common.model.DomainException;
import pe.devfest.scam.core.common.model.Ids;
import pe.devfest.scam.core.evidence.model.Evidence;
import pe.devfest.scam.core.evidence.model.ExtractionStatus;
import pe.devfest.scam.core.evidence.service.EvidenceService;
import pe.devfest.scam.core.investigation.model.EventType;
import pe.devfest.scam.core.investigation.model.Finding;
import pe.devfest.scam.core.investigation.model.Investigation;
import pe.devfest.scam.core.investigation.model.InvestigationEvent;
import pe.devfest.scam.core.investigation.repository.AgentTaskRepository;
import pe.devfest.scam.core.investigation.repository.FindingRepository;
import pe.devfest.scam.core.investigation.repository.InvestigationEventRepository;
import pe.devfest.scam.core.investigation.repository.InvestigationRepository;
import pe.devfest.scam.core.investigation.service.InvestigationCoordinator;
import pe.devfest.scam.core.report.model.CaseReport;
import pe.devfest.scam.core.report.model.ChangeDetector;
import pe.devfest.scam.core.report.model.ContradictionRecord;
import pe.devfest.scam.core.report.model.EvidenceGraphBuilder;
import pe.devfest.scam.core.report.model.RecommendationPolicy;
import pe.devfest.scam.core.report.service.ReportService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class ReportServiceImpl implements ReportService {

    private final CaseFileService cases;
    private final EvidenceService evidence;
    private final InvestigationRepository investigations;
    private final FindingRepository findings;
    private final AgentTaskRepository tasks;
    private final InvestigationEventRepository events;
    private final InvestigationCoordinator coordinator;

    @Autowired
    public ReportServiceImpl(CaseFileService cases, EvidenceService evidence, InvestigationRepository investigations,
            FindingRepository findings, AgentTaskRepository tasks, InvestigationEventRepository events,
            InvestigationCoordinator coordinator) {
        this.cases = cases;
        this.evidence = evidence;
        this.investigations = investigations;
        this.findings = findings;
        this.tasks = tasks;
        this.events = events;
        this.coordinator = coordinator;
    }

    @Override
    public CaseReport build(String caseId) {
        var caseFile = cases.get(caseId);
        List<Evidence> evs = evidence.list(caseId);
        List<Investigation> invs = investigations.findByCase(caseId);
        Investigation latest = invs.isEmpty() ? null : invs.get(invs.size() - 1);
        List<Finding> current = findings.findCurrentByCase(caseId);
        List<Finding> all = findings.findAllByCase(caseId);
        List<ContradictionRecord> contradictions = contradictionHistory(caseId, latest);
        List<ClaimToInvestigate> claims = claimsOf(evs);
        var graph = EvidenceGraphBuilder.build(evs, claims, current, contradictions);
        boolean partial = latest != null && latest.status() == pe.devfest.scam.core.investigation.model.InvestigationStatus.PARTIAL;
        List<String> recommendations = latest == null || latest.status() == pe.devfest.scam.core.investigation.model.InvestigationStatus.RUNNING
                ? List.of() : RecommendationPolicy.recommend(latest.overallRisk(), latest.verdict(), partial);
        return new CaseReport(caseFile, coordinator.isRunning(caseId), evs, invs, latest, current, all, tasks.findByCase(caseId),
                contradictions, ChangeDetector.detect(invs, all), recommendations, graph.nodes(), graph.edges());
    }

    @Override
    public FindingDetail finding(String caseId, String findingId) {
        Finding f = findings.findById(caseId, findingId).orElseThrow(() -> DomainException.notFound("No existe el hallazgo solicitado."));
        List<Finding> versions = findings.findAllByCase(caseId).stream().filter(v -> v.claimId().equals(f.claimId()))
                .sorted(Comparator.comparing(Finding::analyzedAt)).toList();
        Evidence ev = f.evidenceId() == null ? null : evidence.list(caseId).stream().filter(e -> e.id().equals(f.evidenceId())).findFirst().orElse(null);
        return new FindingDetail(f, versions, ev);
    }

    /** Reconstruye las contradicciones desde los eventos del auditor; quedan resueltas si la ultima auditoria ya no las reporta. */
    private List<ContradictionRecord> contradictionHistory(String caseId, Investigation latest) {
        Set<String> stillOpen = latest == null ? Set.of()
                : latest.contradictions().stream().map(c -> String.valueOf(c.subject())).collect(Collectors.toSet());
        Map<String, ContradictionRecord> bySubject = new LinkedHashMap<>();
        for (InvestigationEvent e : events.findByCase(caseId)) {
            if (e.type() != EventType.CONTRADICTION || e.payloadJson() == null) {
                continue;
            }
            JsonNode p = Json.read(e.payloadJson(), JsonNode.class);
            String subject = p.path("subject").asText("");
            List<String> claimIds = new ArrayList<>();
            p.path("claimIds").forEach(n -> claimIds.add(n.asText()));
            String description = e.message().replaceFirst("^Contradicci[oó]n detectada: ", "");
            bySubject.putIfAbsent(subject + "|" + String.join(",", claimIds),
                    new ContradictionRecord(p.path("id").asText(Ids.newId()), subject, description, claimIds, e.at(), !stillOpen.contains(subject)));
        }
        return new ArrayList<>(bySubject.values());
    }

    private List<ClaimToInvestigate> claimsOf(List<Evidence> evidences) {
        List<ClaimToInvestigate> out = new ArrayList<>();
        for (Evidence e : evidences) {
            if (e.extractionStatus() != ExtractionStatus.EXTRACTED || e.extractionJson() == null) {
                continue;
            }
            VisualResponse x = Json.read(e.extractionJson(), VisualResponse.class);
            for (ExtractedClaim c : x.claims() == null ? List.<ExtractedClaim>of() : x.claims()) {
                out.add(new ClaimToInvestigate(Ids.shortOf(e.id()) + "-" + c.id(), e.id(), c.type(), c.value(), c.text()));
            }
        }
        return out;
    }
}
