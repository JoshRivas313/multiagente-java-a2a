package pe.devfest.scam.core.investigation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import pe.devfest.scam.contracts.AgentIds;
import pe.devfest.scam.contracts.AuditVerdict;
import pe.devfest.scam.contracts.RiskLevel;
import pe.devfest.scam.contracts.VerificationStatus;
import pe.devfest.scam.core.casefile.model.CaseStatus;
import pe.devfest.scam.core.casefile.service.CaseFileService;
import pe.devfest.scam.core.common.model.DomainException;
import pe.devfest.scam.core.common.model.Ids;
import pe.devfest.scam.core.evidence.model.Evidence;
import pe.devfest.scam.core.evidence.model.EvidenceKind;
import pe.devfest.scam.core.evidence.model.ExtractionStatus;
import pe.devfest.scam.core.evidence.repository.EvidenceRepository;
import pe.devfest.scam.core.evidence.service.EvidenceService;
import pe.devfest.scam.core.investigation.model.EventType;
import pe.devfest.scam.core.investigation.model.Finding;
import pe.devfest.scam.core.investigation.model.Investigation;
import pe.devfest.scam.core.investigation.model.InvestigationEvent;
import pe.devfest.scam.core.investigation.model.InvestigationStatus;
import pe.devfest.scam.core.investigation.repository.FindingRepository;
import pe.devfest.scam.core.investigation.service.EventStream;
import pe.devfest.scam.core.investigation.service.InvestigationCoordinator;
import pe.devfest.scam.core.report.model.CaseReport;
import pe.devfest.scam.core.report.service.ReportService;
import pe.devfest.scam.core.support.ScriptedAgentGateway;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Pruebas del coordinador: rondas, rechazo del auditor, reintentos y fallos sin inventar resultados. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CoordinatorFlowTest {

    @Autowired CaseFileService cases;
    @Autowired EvidenceService evidence;
    @Autowired EvidenceRepository evidenceRepository;
    @Autowired InvestigationCoordinator coordinator;
    @Autowired FindingRepository findings;
    @Autowired EventStream events;
    @Autowired ReportService reports;
    @Autowired ScriptedAgentGateway gateway;

    @BeforeEach
    @org.junit.jupiter.api.AfterEach
    void reset() {
        gateway.reset();
    }

    private String newCase(String... texts) {
        String id = cases.create("Caso de prueba", "desc").id();
        for (String t : texts) {
            evidence.addText(id, t);
        }
        return id;
    }

    private Investigation run(String caseId) throws InterruptedException {
        Investigation inv = coordinator.start(caseId, "prueba");
        coordinator.awaitIdle(caseId, 60_000);
        return coordinator.list(caseId).stream().filter(i -> i.id().equals(inv.id())).findFirst().orElseThrow();
    }

    private List<EventType> eventTypes(String caseId) {
        return events.history(caseId).stream().map(InvestigationEvent::type).toList();
    }

    @Test
    void auditorRejectsThenCoordinatorRequestsAdditionalInvestigation() throws Exception {
        String id = newCase("Valida tu cuenta en https://banco-falso.example/login ahora");

        Investigation inv = run(id);

        // El investigador se invoco dos veces: ronda 1 (todas las afirmaciones) y ronda 2 (solo lo que pidio el auditor, con 2da fuente).
        assertThat(gateway.investigatorCalls.get()).isEqualTo(2);
        assertThat(gateway.auditorCalls.get()).isEqualTo(2);
        assertThat(gateway.investigationRequests.get(0).round()).isEqualTo(1);
        var second = gateway.investigationRequests.get(1);
        assertThat(second.round()).isEqualTo(2);
        assertThat(second.requestedSources()).contains(AgentIds.SRC_ADVISORY);
        assertThat(second.reason()).contains("segunda fuente");

        assertThat(inv.status()).isEqualTo(InvestigationStatus.COMPLETED);
        assertThat(inv.verdict()).isEqualTo(AuditVerdict.ACCEPTED);
        assertThat(inv.rounds()).isEqualTo(2);

        // La conclusion cambio por la nueva verificacion y el historial conserva ambas versiones.
        List<Finding> current = findings.findCurrentByCase(id);
        assertThat(current).extracting(Finding::status).containsOnly(VerificationStatus.REFUTED);
        assertThat(findings.findAllByCase(id)).hasSize(2).extracting(Finding::superseded).containsExactly(true, false);

        assertThat(eventTypes(id)).contains(EventType.A2A_DELEGATION, EventType.TASK_UPDATE, EventType.FINDING, EventType.AUDIT_COMPLETED,
                EventType.REINVESTIGATION_REQUESTED, EventType.INVESTIGATION_COMPLETED);
        assertThat(events.history(id).stream().filter(e -> e.type() == EventType.REINVESTIGATION_REQUESTED)).hasSize(1);
        // Pasos ReAct recibidos por A2A -> eventos TOOL_CALL persistidos, con agente, herramienta y observacion (2 rondas x (2 + 1) pasos).
        var toolCalls = events.history(id).stream().filter(e -> e.type() == EventType.TOOL_CALL).toList();
        assertThat(toolCalls).hasSize(6);
        assertThat(toolCalls).extracting(InvestigationEvent::agent).contains(AgentIds.INVESTIGATOR, AgentIds.AUDITOR);
        assertThat(toolCalls.get(0).message()).contains("inspect_domain").contains("dominio analizado");
        assertThat(toolCalls.get(0).payloadJson()).contains("\"tool\":\"inspect_domain\"").contains("\"origin\":\"MODEL\"").contains("durationMs");
        assertThat(toolCalls.get(0).correlationId()).contains("#r1-investigate");
        assertThat(cases.get(id).status()).isEqualTo(CaseStatus.COMPLETED);

        CaseReport report = reports.build(id);
        assertThat(report.changes()).anyMatch(c -> c.contains("reverificada") && c.contains("REFUTED"));
        assertThat(report.tasks()).hasSize(5); // extraccion + 2 investigaciones + 2 auditorias
        assertThat(report.tasks()).allMatch(t -> t.state().equals("COMPLETED") && t.a2aTaskId() != null);
    }

    @Test
    void reinvestigationLoopIsBoundedByMaxRounds() throws Exception {
        String id = newCase("Visita https://otro.example/x");
        // Un auditor "terco" que siempre pide mas, incluso en la ultima ronda.
        gateway.auditScript = req -> {
            var base = ScriptedAgentGateway.defaultAudit(req);
            var claim = req.claims().get(0);
            return new pe.devfest.scam.contracts.AuditResponse(req.caseId(), req.round(), AuditVerdict.NEEDS_MORE_EVIDENCE, RiskLevel.HIGH, List.of(),
                    List.of(new pe.devfest.scam.contracts.VerificationRequestItem(claim, "siempre mas", List.of(AgentIds.SRC_ADVISORY))),
                    base.assessment(), List.of());
        };

        Investigation inv = run(id);

        assertThat(gateway.investigatorCalls.get()).as("no mas de maxRounds=3 rondas").isEqualTo(3);
        assertThat(inv.status()).isEqualTo(InvestigationStatus.COMPLETED);
        assertThat(inv.rounds()).isEqualTo(3);
    }

    @Test
    void unavailableInvestigatorFailsWithControlledErrorAndInventsNothing() throws Exception {
        String id = newCase("Visita https://x.example/y");
        gateway.investigatorDown = true;

        Investigation inv = run(id);

        assertThat(gateway.investigatorCalls.get()).as("reintentos (1 + 2)").isEqualTo(3);
        assertThat(inv.status()).isEqualTo(InvestigationStatus.FAILED);
        assertThat(inv.errors()).anyMatch(e -> e.contains("investigator-agent") && e.contains("no esta disponible"));
        assertThat(findings.findAllByCase(id)).as("no se inventan hallazgos").isEmpty();
        assertThat(gateway.auditorCalls.get()).as("sin hallazgos no hay nada que auditar").isZero();
        assertThat(eventTypes(id)).doesNotContain(EventType.FINDING);
        assertThat(events.history(id).stream().filter(e -> e.type() == EventType.ERROR).count()).isGreaterThanOrEqualTo(3);
        assertThat(cases.get(id).status()).isEqualTo(CaseStatus.FAILED);
        assertThat(reports.build(id).latest().overallRisk()).isEqualTo(RiskLevel.UNKNOWN);
    }

    @Test
    void unavailableAuditorKeepsFindingsAsPartialResult() throws Exception {
        String id = newCase("Visita https://x.example/y");
        gateway.auditorDown = true;

        Investigation inv = run(id);

        assertThat(inv.status()).isEqualTo(InvestigationStatus.PARTIAL);
        assertThat(inv.verdict()).as("sin auditoría no hay veredicto").isNull();
        assertThat(inv.assessment()).contains("no fueron auditados");
        assertThat(inv.limitations()).anyMatch(l -> l.contains("Sin auditoría"));
        assertThat(findings.findCurrentByCase(id)).isNotEmpty();
        assertThat(cases.get(id).status()).isEqualTo(CaseStatus.PARTIAL);
        assertThat(reports.build(id).recommendations()).anyMatch(r -> r.contains("parcial"));
    }

    @Test
    void failureOnOneEvidenceDoesNotLoseTheOthers() throws Exception {
        // La regla actual admite una evidencia por caso; un caso anterior a la regla puede tener varias. Se guarda la segunda
        // directamente en el repositorio para seguir cubriendo que el coordinador no pierde las evidencias que si se analizaron.
        String id = newCase("Visita https://bueno.example/a");
        String legacy = "FALLA esta evidencia hace fallar al agente visual";
        evidenceRepository.save(new Evidence(Ids.newId(), id, EvidenceKind.TEXT, "mensaje-pegado.txt", null, "text/plain", legacy.length(),
                "0".repeat(64), legacy, null, ExtractionStatus.PENDING, java.time.Instant.now()));

        Investigation inv = run(id);

        assertThat(inv.status()).isEqualTo(InvestigationStatus.PARTIAL);
        assertThat(inv.errors()).anyMatch(e -> e.contains("Agente visual"));
        assertThat(findings.findCurrentByCase(id)).isNotEmpty();
        var statuses = evidence.list(id).stream().map(e -> e.extractionStatus().name()).toList();
        assertThat(statuses).containsExactlyInAnyOrder("EXTRACTED", "FAILED");
    }

    @Test
    void allExtractionsFailingEndsInControlledFailure() throws Exception {
        String id = newCase("FALLA total");

        Investigation inv = run(id);

        assertThat(inv.status()).isEqualTo(InvestigationStatus.FAILED);
        assertThat(findings.findAllByCase(id)).isEmpty();
        assertThat(gateway.investigatorCalls.get()).isZero();
    }

    @Test
    void secondRunOnlyInvestigatesNewClaimsAndExplainsChanges() throws Exception {
        String id = newCase("Visita https://primero.example/a");
        run(id);
        int callsAfterFirst = gateway.investigatorCalls.get();

        // Regla de negocio: una sola evidencia por caso. Para cambiarla se elimina la actual y se agrega la nueva.
        evidence.delete(id, evidence.list(id).get(0).id());
        evidence.addText(id, "Tambien https://segundo.example/b es oficial");
        Investigation second = run(id);

        var firstRequestOfSecondRun = gateway.investigationRequests.get(callsAfterFirst);
        assertThat(firstRequestOfSecondRun.claims()).as("solo afirmaciones nuevas").hasSize(2)
                .allMatch(c -> c.value().contains("segundo.example"));
        assertThat(second.status()).isEqualTo(InvestigationStatus.COMPLETED);
        assertThat(coordinator.list(id)).hasSize(2);
        assertThat(reports.build(id).changes()).anyMatch(c -> c.startsWith("Nueva afirmación investigada"));
    }

    @Test
    void concurrentInvestigationOnSameCaseIsRejected() throws Exception {
        String id = newCase("Visita https://lento.example/a");
        gateway.investigatorDelayMillis = 600;

        coordinator.start(id, "primera");
        assertThatThrownBy(() -> coordinator.start(id, "segunda")).isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).httpStatus()).isEqualTo(409));
        coordinator.awaitIdle(id, 60_000);
        assertThat(coordinator.list(id)).hasSize(1);
    }

    @Test
    void startingWithoutEvidenceIsRejected() {
        String id = cases.create("Vacio", "").id();
        assertThatThrownBy(() -> coordinator.start(id, "x")).isInstanceOf(DomainException.class).hasMessageContaining("al menos una evidencia");
    }
}
