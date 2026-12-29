package pe.devfest.scam.core.investigation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import pe.devfest.scam.contracts.ClaimType;
import pe.devfest.scam.contracts.Contradiction;
import pe.devfest.scam.contracts.RiskLevel;
import pe.devfest.scam.contracts.SourceReference;
import pe.devfest.scam.contracts.VerificationRecord;
import pe.devfest.scam.contracts.VerificationStatus;
import pe.devfest.scam.core.casefile.model.CaseFile;
import pe.devfest.scam.core.casefile.model.CaseStatus;
import pe.devfest.scam.core.casefile.repository.CaseFileRepository;
import pe.devfest.scam.core.common.model.Ids;
import pe.devfest.scam.core.investigation.model.AgentTask;
import pe.devfest.scam.core.investigation.model.EventType;
import pe.devfest.scam.core.investigation.model.Finding;
import pe.devfest.scam.core.investigation.model.Investigation;
import pe.devfest.scam.core.investigation.model.InvestigationEvent;
import pe.devfest.scam.core.investigation.model.InvestigationStatus;
import pe.devfest.scam.core.investigation.model.TaskKind;
import pe.devfest.scam.core.investigation.repository.AgentTaskRepository;
import pe.devfest.scam.core.investigation.repository.FindingRepository;
import pe.devfest.scam.core.investigation.repository.InvestigationEventRepository;
import pe.devfest.scam.core.investigation.repository.InvestigationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Persistencia real sobre SQLite (migraciones Flyway aplicadas al arrancar). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PersistenceTest {

    private static final Instant T = Instant.parse("2026-11-23T12:00:00Z");

    @Autowired CaseFileRepository cases;
    @Autowired InvestigationRepository investigations;
    @Autowired AgentTaskRepository tasks;
    @Autowired FindingRepository findings;
    @Autowired InvestigationEventRepository events;

    private String newCase() {
        String id = Ids.newId();
        cases.save(CaseFile.open(id, "Persistencia", "d", T));
        return id;
    }

    private Finding finding(String caseId, String invId, String claimId, VerificationStatus st, int sec) {
        return new Finding(Ids.newId(), invId, caseId, 1, claimId, "ev", ClaimType.URL, "d.com", "claim", st, RiskLevel.HIGH,
                List.of(new SourceReference("OFFICIAL_REGISTRY", "Registro", "no figura")), "investigator-agent", T.plusSeconds(sec),
                "explicacion", List.of("limite 1", "limite 2"),
                List.of(new VerificationRecord("DomainInspectionTool", "x", "2 indicadores", true, null, T.plusSeconds(sec))), false);
    }

    @Test
    void caseFileRoundTripAndStatusUpdate() {
        String id = newCase();
        assertThat(cases.findById(id)).get().satisfies(c -> {
            assertThat(c.status()).isEqualTo(CaseStatus.OPEN);
            assertThat(c.createdAt()).isEqualTo(T);
        });
        cases.save(cases.findById(id).orElseThrow().withStatus(CaseStatus.PARTIAL, "detalle", T.plusSeconds(5)));
        assertThat(cases.findById(id).orElseThrow()).extracting(CaseFile::status, CaseFile::statusDetail).containsExactly(CaseStatus.PARTIAL, "detalle");
        assertThat(cases.findRecent(100_000, 0)).extracting(CaseFile::id).contains(id);
        assertThat(cases.findById("nope")).isEmpty();
    }

    @Test
    void investigationKeepsJsonColumnsAndRunningRecovery() {
        String caseId = newCase();
        Investigation inv = investigations.save(Investigation.start(Ids.newId(), caseId, "inicial", T));
        assertThat(investigations.findRunning()).extracting(Investigation::id).contains(inv.id());

        Investigation done = investigations.save(inv.withRounds(2).finish(InvestigationStatus.COMPLETED,
                pe.devfest.scam.contracts.AuditVerdict.ACCEPTED, RiskLevel.HIGH, "valoracion", List.of("lim"),
                List.of(new Contradiction("k1", "d.com", List.of("a", "b"), "desc")), List.of("e1"), T.plusSeconds(9)));
        var loaded = investigations.findById(done.id()).orElseThrow();
        assertThat(loaded.contradictions()).singleElement().satisfies(k -> assertThat(k.claimIds()).containsExactly("a", "b"));
        assertThat(loaded.limitations()).containsExactly("lim");
        assertThat(loaded.errors()).containsExactly("e1");
        assertThat(loaded.rounds()).isEqualTo(2);
        assertThat(investigations.findRunning()).extracting(Investigation::id).doesNotContain(done.id());
    }

    @Test
    void agentTasksPersistA2aIdentifiers() {
        String caseId = newCase();
        Investigation inv = investigations.save(Investigation.start(Ids.newId(), caseId, "t", T));
        AgentTask task = tasks.save(new AgentTask(Ids.newId(), inv.id(), caseId, "visual-agent", TaskKind.EXTRACTION, 0, "SUBMITTED", null, null,
                "corr-1", null, null, T, T));
        tasks.save(task.withState("WORKING", "a2a-task-9", "ctx-9", T.plusSeconds(1)));
        assertThat(tasks.findByCase(caseId)).singleElement().satisfies(t -> {
            assertThat(t.state()).isEqualTo("WORKING");
            assertThat(t.a2aTaskId()).isEqualTo("a2a-task-9");
            assertThat(t.contextId()).isEqualTo("ctx-9");
            assertThat(t.correlationId()).isEqualTo("corr-1");
        });
    }

    @Test
    void findingsSupersedePreviousVersionsAndKeepVerifications() {
        String caseId = newCase();
        Investigation inv = investigations.save(Investigation.start(Ids.newId(), caseId, "t", T));
        Finding v1 = findings.saveSupersedingPrevious(finding(caseId, inv.id(), "c1", VerificationStatus.SUSPICIOUS, 1));
        Finding other = findings.saveSupersedingPrevious(finding(caseId, inv.id(), "c2", VerificationStatus.UNVERIFIABLE, 2));
        Finding v2 = findings.saveSupersedingPrevious(finding(caseId, inv.id(), "c1", VerificationStatus.REFUTED, 3));

        assertThat(findings.findCurrentByCase(caseId)).extracting(Finding::id).containsExactlyInAnyOrder(other.id(), v2.id());
        List<Finding> all = findings.findAllByCase(caseId);
        assertThat(all).hasSize(3);
        assertThat(all.stream().filter(f -> f.id().equals(v1.id())).findFirst().orElseThrow().superseded()).isTrue();
        Finding loaded = findings.findById(caseId, v2.id()).orElseThrow();
        assertThat(loaded.verifications()).singleElement().satisfies(v -> assertThat(v.tool()).isEqualTo("DomainInspectionTool"));
        assertThat(loaded.sources()).extracting(SourceReference::sourceId).containsExactly("OFFICIAL_REGISTRY");
        assertThat(loaded.limitations()).containsExactly("limite 1", "limite 2");
        assertThat(findings.findById("otro-caso", v2.id())).isEmpty();
    }

    @Test
    void eventsGetMonotonicIdsAndKeepOrder() {
        String caseId = newCase();
        InvestigationEvent a = events.save(new InvestigationEvent(null, caseId, null, EventType.TASK_CREATED, "c", "visual-agent", "uno", "{\"k\":1}", T));
        InvestigationEvent b = events.save(new InvestigationEvent(null, caseId, null, EventType.ERROR, "c", "visual-agent", "dos", null, T.plusSeconds(1)));
        assertThat(a.id()).isNotNull();
        assertThat(b.id()).isGreaterThan(a.id());
        assertThat(events.findByCase(caseId)).extracting(InvestigationEvent::message).containsExactly("uno", "dos");
        assertThat(events.findByCase(caseId).get(0).payloadJson()).isEqualTo("{\"k\":1}");
    }
}
