package pe.devfest.scam.investigator.a2a;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.a2a.spec.TaskState;
import io.a2a.spec.TextPart;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import pe.devfest.scam.contracts.AgentIds;
import pe.devfest.scam.contracts.ClaimToInvestigate;
import pe.devfest.scam.contracts.ClaimType;
import pe.devfest.scam.contracts.InvestigationRequest;
import pe.devfest.scam.contracts.InvestigationResponse;
import pe.devfest.scam.contracts.Json;
import pe.devfest.scam.contracts.VerificationStatus;
import pe.devfest.scam.investigator.support.A2aTestClient;

/** Contrato A2A real del agente investigador con el cliente oficial del SDK y las herramientas/fuentes reales. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT, properties = {"server.port=18082", "agent.public-url=http://127.0.0.1:18082"})
class InvestigatorAgentA2ATest {

    private static final String URL = "http://127.0.0.1:18082";

    @Test
    void publishesItsAgentCardWithTheInvestigationSkill() throws Exception {
        var card = A2aTestClient.card(URL);
        assertThat(card.name()).isEqualTo("Agente investigador");
        assertThat(card.skills()).extracting(s -> s.id()).containsExactly(AgentIds.SKILL_INVESTIGATE);
        assertThat(card.capabilities().streaming()).isTrue();
        assertThat(card.defaultInputModes()).containsExactly("application/json");
    }

    @Test
    void investigatesClaimsDelegatedOverA2AAndReturnsStructuredFindings() throws Exception {
        var request = new InvestigationRequest("case-1", 1, "inicial",
                List.of(new ClaimToInvestigate("e1-c1", "e1", ClaimType.URL, "https://bancoandino-validar.com/acceso", "enlace")),
                List.of(new ClaimToInvestigate("e1-c2", "e1", ClaimType.ORGANIZATION, "BANCO ANDINO", "org")), List.of());

        var task = A2aTestClient.send(URL, List.of(new TextPart(Json.write(request))));

        assertThat(task.getStatus().state()).isEqualTo(TaskState.COMPLETED);
        InvestigationResponse result = Json.read(A2aTestClient.artifactText(task), InvestigationResponse.class);
        assertThat(result.caseId()).isEqualTo("case-1");
        assertThat(result.round()).isEqualTo(1);
        assertThat(result.findings()).singleElement().satisfies(f -> {
            assertThat(f.claimId()).isEqualTo("e1-c1");
            assertThat(f.status()).isEqualTo(VerificationStatus.SUSPICIOUS);
            assertThat(f.analyzedAt()).isNotNull();
            assertThat(f.verifications()).isNotEmpty();
        });
        assertThat(task.getArtifacts().get(0).metadata()).containsEntry(AgentIds.META_CORRELATION, "case-1#r1");
    }

    @Autowired pe.devfest.scam.investigator.support.FakeReActPlanner planner;

    @Test
    void reactStepsTravelAsLiveA2AStatusUpdatesBeforeTheTaskCompletes() throws Exception {
        planner.reset();
        planner.then("inspect_domain", "1");
        planner.then("check_registry", "1");
        planner.finish("ok");
        var request = new InvestigationRequest("case-1", 1, "inicial",
                List.of(new ClaimToInvestigate("e1-c1", "e1", ClaimType.URL, "https://bancoandino-validar.com/acceso", "enlace")), List.of(), List.of());

        var out = A2aTestClient.sendCollectingSteps(URL, List.of(new TextPart(Json.write(request))));

        assertThat(out.task().getStatus().state()).isEqualTo(TaskState.COMPLETED);
        assertThat(out.steps()).extracting(s -> s.tool()).containsExactly("inspect_domain", "check_registry");
        assertThat(out.steps().get(0).observation()).contains("bancoandino-validar.com");
        assertThat(out.states()).contains("WORKING");
        planner.reset();
    }

    @Test
    void secondSourceRequestedByTheAuditorChangesTheOutcome() throws Exception {
        var request = new InvestigationRequest("case-1", 2, "auditor pidio 2da fuente",
                List.of(new ClaimToInvestigate("e1-c1", "e1", ClaimType.URL, "https://bancoandino-validar.com/acceso", "enlace")),
                List.of(), List.of(AgentIds.SRC_ADVISORY));
        var task = A2aTestClient.send(URL, List.of(new TextPart(Json.write(request))));
        var f = Json.read(A2aTestClient.artifactText(task), InvestigationResponse.class).findings().get(0);
        assertThat(f.status()).isEqualTo(VerificationStatus.REFUTED);
        assertThat(f.sources()).extracting(s -> s.sourceId()).contains(AgentIds.SRC_ADVISORY);
    }

    @Test
    void invalidRequestsFailTheTaskWithoutInventingFindings() throws Exception {
        var empty = A2aTestClient.send(URL, List.of(new TextPart(Json.write(new InvestigationRequest("c", 1, "r", List.of(), List.of(), List.of())))));
        assertThat(empty.getStatus().state()).isEqualTo(TaskState.FAILED);
        assertThat(A2aTestClient.statusText(empty)).contains("No hay afirmaciones");
        assertThat(empty.getArtifacts()).isNullOrEmpty();

        var garbage = A2aTestClient.send(URL, List.of(new TextPart("{no es json")));
        assertThat(garbage.getStatus().state()).isEqualTo(TaskState.FAILED);
    }
}
