package pe.devfest.scam.core.investigation.service.impl;

import pe.devfest.scam.core.casefile.model.CaseStatus;
import pe.devfest.scam.core.casefile.service.CaseFileService;
import pe.devfest.scam.core.common.model.DomainException;
import pe.devfest.scam.core.evidence.model.Evidence;
import pe.devfest.scam.core.evidence.service.EvidenceService;
import pe.devfest.scam.core.investigation.model.InvestigationStatus;
import pe.devfest.scam.core.investigation.repository.AgentTaskRepository;
import pe.devfest.scam.core.investigation.repository.FindingRepository;
import pe.devfest.scam.core.investigation.repository.InvestigationEventRepository;
import pe.devfest.scam.core.investigation.repository.InvestigationRepository;
import pe.devfest.scam.core.investigation.service.CaseManagement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class CaseManagementImpl implements CaseManagement {

    private final CaseFileService cases;
    private final EvidenceService evidence;
    private final InvestigationRepository investigations;
    private final FindingRepository findings;
    private final AgentTaskRepository tasks;
    private final InvestigationEventRepository events;

    @Autowired
    public CaseManagementImpl(CaseFileService cases, EvidenceService evidence, InvestigationRepository investigations,
            FindingRepository findings, AgentTaskRepository tasks, InvestigationEventRepository events) {
        this.cases = cases;
        this.evidence = evidence;
        this.investigations = investigations;
        this.findings = findings;
        this.tasks = tasks;
        this.events = events;
    }

    @Override
    @Transactional
    public void deleteEvidence(String caseId, String evidenceId) {
        requireNotRunning(caseId);
        evidence.get(caseId, evidenceId);              // 404 si no pertenece al caso
        findings.supersedeByEvidence(caseId, evidenceId);
        evidence.delete(caseId, evidenceId);
    }

    @Override
    @Transactional
    public void deleteCase(String caseId) {
        requireNotRunning(caseId);
        cases.get(caseId);                             // 404 si no existe
        findings.deleteByCase(caseId);
        tasks.deleteByCase(caseId);
        events.deleteByCase(caseId);
        investigations.deleteByCase(caseId);
        for (Evidence e : evidence.list(caseId)) {
            evidence.delete(caseId, e.id());
        }
        cases.delete(caseId);
    }

    private void requireNotRunning(String caseId) {
        boolean running = cases.get(caseId).status() == CaseStatus.INVESTIGATING
                || investigations.findByCase(caseId).stream().anyMatch(i -> i.status() == InvestigationStatus.RUNNING);
        if (running) {
            throw DomainException.conflict("Hay una investigación en curso: espera a que termine para eliminar.");
        }
    }
}
