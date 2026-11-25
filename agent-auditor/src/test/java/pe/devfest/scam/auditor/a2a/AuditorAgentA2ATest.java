package pe.devfest.scam.auditor.a2a;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.a2a.spec.TaskState;
import io.a2a.spec.TextPart;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import pe.devfest.scam.auditor.support.A2aTestClient;
import pe.devfest.scam.auditor.contract.AgentIds;
import pe.devfest.scam.auditor.contract.AuditRequest;
import pe.devfest.scam.auditor.contract.AuditResponse;
import pe.devfest.scam.auditor.contract.AuditVerdict;
import pe.devfest.scam.auditor.contract.ClaimToInvestigate;
import pe.devfest.scam.auditor.contract.ClaimType;
import pe.devfest.scam.auditor.contract.FindingDto;
import pe.devfest.scam.auditor.contract.Json;
import pe.devfest.scam.auditor.contract.RiskLevel;
import pe.devfest.scam.auditor.contract.VerificationStatus;

/** Contrato A2A real del agente auditor: rechaza una conclusion insuficiente y devuelve solicitudes de verificacion. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT, properties = {"server.port=18083", "agent.public-url=http://127.0.0.1:18083"})
class AuditorAgentA2ATest {

    private static final String URL = "http://127.0.0.1:18083";

    private static FindingDto finding(String id, ClaimType type, VerificationStatus st) {
        return new FindingDto(id, "e1", type, "bancoandino-validar.com", "claim " + id, st, RiskLevel.HIGH, List.of(), "investigator-agent",
                Instant.EPOCH, "exp", List.of(), List.of());
    }

    @Test
    void publishesItsAgentCard() throws Exception {
        var card = A2aTestClient.card(URL);
        assertThat(card.name()).isEqualTo("Agente auditor");
        assertThat(card.skills()).extracting(s -> s.id()).containsExactly(AgentIds.SKILL_AUDIT);
    }

    @Test
    void auditorRejectsInsufficientEvidenceAndAsksForAnotherVerification() throws Exception {
        var f = finding("e1-c1", ClaimType.URL, VerificationStatus.SUSPICIOUS);
        var request = new AuditRequest("case-1", 1, 3, List.of(f),
                List.of(new ClaimToInvestigate("e1-c1", "e1", ClaimType.URL, "https://bancoandino-validar.com/x", "enlace")));

        var task = A2aTestClient.send(URL, List.of(new TextPart(Json.write(request))));

        assertThat(task.getStatus().state()).isEqualTo(TaskState.COMPLETED);
        AuditResponse result = Json.read(A2aTestClient.artifactText(task), AuditResponse.class);
        assertThat(result.verdict()).isEqualTo(AuditVerdict.NEEDS_MORE_EVIDENCE);
        assertThat(result.verificationRequests()).singleElement().satisfies(r -> {
            assertThat(r.claim().claimId()).isEqualTo("e1-c1");
            assertThat(r.requestedSources()).containsExactly(AgentIds.SRC_ADVISORY);
        });
        assertThat(result.assessment()).isNotBlank();
        assertThat(task.getArtifacts().get(0).metadata()).containsEntry(AgentIds.META_CORRELATION, "case-1#r1");
    }

    @Autowired pe.devfest.scam.auditor.support.FakeReActPlanner planner;

    @Test
    void reactStepsTravelAsLiveA2AStatusUpdates() throws Exception {
        planner.reset();
        planner.then("check_contradictions", "");
        planner.then("check_source_coverage", "");
        planner.then("request_verification", "1");
        planner.finish();
        var request = new AuditRequest("case-1", 1, 3, List.of(finding("e1-c1", ClaimType.URL, VerificationStatus.SUSPICIOUS)),
                List.of(new ClaimToInvestigate("e1-c1", "e1", ClaimType.URL, "https://bancoandino-validar.com/x", "enlace")));

        var out = A2aTestClient.sendCollectingSteps(URL, List.of(new TextPart(Json.write(request))));

        assertThat(out.task().getStatus().state()).isEqualTo(TaskState.COMPLETED);
        assertThat(out.steps()).extracting(s -> s.tool()).containsExactly("check_contradictions", "check_source_coverage", "request_verification");
        assertThat(out.steps()).allMatch(s -> s.agent().equals(AgentIds.AUDITOR));
        planner.reset();
    }

    @Test
    void detectsAContradictionBetweenAnAssertionAndAnEarlierFinding() throws Exception {
        var request = new AuditRequest("case-1", 1, 3, List.of(
                finding("e1-c1", ClaimType.URL, VerificationStatus.REFUTED),
                finding("e2-c4", ClaimType.OFFICIAL_ASSERTION, VerificationStatus.SUSPICIOUS)), List.of());

        var result = Json.read(A2aTestClient.artifactText(A2aTestClient.send(URL, List.of(new TextPart(Json.write(request))))), AuditResponse.class);

        assertThat(result.contradictions()).singleElement().satisfies(k -> assertThat(k.claimIds()).containsExactly("e2-c4", "e1-c1"));
        assertThat(result.verdict()).isEqualTo(AuditVerdict.NEEDS_MORE_EVIDENCE);
        assertThat(result.verificationRequests().get(0).claim().claimId()).isEqualTo("e2-c4");
    }

    @Test
    void emptyAuditRequestsFailTheTask() throws Exception {
        var task = A2aTestClient.send(URL, List.of(new TextPart(Json.write(new AuditRequest("c", 1, 3, List.of(), List.of())))));
        assertThat(task.getStatus().state()).isEqualTo(TaskState.FAILED);
        assertThat(A2aTestClient.statusText(task)).contains("No hay hallazgos");
    }
}
