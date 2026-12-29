package pe.devfest.scam.core.investigation;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.restassured.http.ContentType;
import pe.devfest.scam.contracts.AgentIds;
import pe.devfest.scam.contracts.AuditVerdict;
import pe.devfest.scam.core.casefile.service.CaseFileService;
import pe.devfest.scam.core.evidence.service.EvidenceService;
import pe.devfest.scam.core.investigation.model.EventType;
import pe.devfest.scam.core.investigation.model.Investigation;
import pe.devfest.scam.core.investigation.model.InvestigationEvent;
import pe.devfest.scam.core.investigation.model.InvestigationStatus;
import pe.devfest.scam.core.investigation.model.RunOptions;
import pe.devfest.scam.core.investigation.service.EventStream;
import pe.devfest.scam.core.investigation.service.InvestigationCoordinator;
import pe.devfest.scam.core.support.ScriptedAgentGateway;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Opciones de ejecucion (auditoria, perfil de fuentes) y distincion entre llamadas internas y delegaciones A2A. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RunOptionsTest {
    @org.springframework.boot.test.web.server.LocalServerPort int port;
    @org.junit.jupiter.api.BeforeEach void restAssuredPort() { io.restassured.RestAssured.port = port; }

    @Autowired CaseFileService cases;
    @Autowired EvidenceService evidence;
    @Autowired InvestigationCoordinator coordinator;
    @Autowired EventStream events;
    @Autowired ScriptedAgentGateway gateway;

    @BeforeEach
    @AfterEach
    void reset() {
        gateway.reset();
    }

    private String newCase() {
        String id = cases.create("Caso de opciones", "desc").id();
        evidence.addText(id, "Valida tu cuenta en https://banco-falso.example/login ahora");
        return id;
    }

    private Investigation run(String caseId, RunOptions options) throws InterruptedException {
        Investigation inv = coordinator.start(caseId, "prueba", options);
        coordinator.awaitIdle(caseId, 60_000);
        return coordinator.list(caseId).stream().filter(i -> i.id().equals(inv.id())).findFirst().orElseThrow();
    }

    @Test
    void withoutAuditTheRunCompletesAndDeclaresTheMissingAudit() throws Exception {
        String id = newCase();

        Investigation inv = run(id, new RunOptions(false, RunOptions.Sources.BASICAS));

        assertThat(gateway.auditorCalls.get()).as("no se llama al auditor").isZero();
        assertThat(inv.status()).isEqualTo(InvestigationStatus.COMPLETED);
        assertThat(inv.verdict()).as("sin auditoría no hay veredicto").isNull();
        assertThat(inv.limitations()).anyMatch(l -> l.contains("Sin auditoría independiente"));
        assertThat(inv.assessment()).isEqualTo("resumen ronda 1");       // el resumen del investigador, no uno inventado
        assertThat(events.history(id)).extracting(InvestigationEvent::type).doesNotContain(EventType.AUDIT_COMPLETED);
    }

    @Test
    void allSourcesFromRoundOneRemovesTheStructuralSecondRound() throws Exception {
        String id = newCase();

        Investigation inv = run(id, new RunOptions(true, RunOptions.Sources.TODAS));

        assertThat(gateway.investigationRequests).hasSize(1);
        assertThat(gateway.investigationRequests.get(0).requestedSources()).contains(AgentIds.SRC_ADVISORY);
        assertThat(inv.rounds()).isEqualTo(1);
        assertThat(inv.verdict()).as("el auditor aprueba sin inventar una 2.a ronda").isEqualTo(AuditVerdict.ACCEPTED);
        assertThat(gateway.auditorCalls.get()).isEqualTo(1);
    }

    @Test
    void basicSourcesKeepTheOriginalCorroborationGate() throws Exception {
        String id = newCase();

        Investigation inv = run(id, new RunOptions(true, RunOptions.Sources.BASICAS));

        assertThat(gateway.investigationRequests).hasSize(2);
        assertThat(gateway.investigationRequests.get(0).requestedSources()).isEmpty();
        assertThat(gateway.investigationRequests.get(1).requestedSources()).contains(AgentIds.SRC_ADVISORY);
        assertThat(inv.rounds()).isEqualTo(2);
    }

    @Test
    void internalCallsAreNeverReportedAsA2aDelegations() throws Exception {
        gateway.local = Set.of(AgentIds.VISUAL, AgentIds.INVESTIGATOR);
        String id = newCase();

        run(id, new RunOptions(true, RunOptions.Sources.BASICAS));

        List<InvestigationEvent> all = events.history(id);
        assertThat(all).filteredOn(e -> e.type() == EventType.LOCAL_CALL).extracting(InvestigationEvent::agent)
                .containsOnly(AgentIds.VISUAL, AgentIds.INVESTIGATOR);
        assertThat(all).filteredOn(e -> e.type() == EventType.A2A_DELEGATION).extracting(InvestigationEvent::agent)
                .as("solo la auditoría cruza A2A").containsOnly(AgentIds.AUDITOR);
        assertThat(all).filteredOn(e -> e.type() == EventType.LOCAL_CALL).allMatch(e -> e.message().startsWith("Llamada interna a "));
        assertThat(all).filteredOn(e -> e.type() == EventType.TASK_UPDATE && AgentIds.INVESTIGATOR.equals(e.agent()))
                .allMatch(e -> e.message().startsWith("Tarea interna de "));
        assertThat(all).filteredOn(e -> e.type() == EventType.TASK_UPDATE && AgentIds.AUDITOR.equals(e.agent()))
                .allMatch(e -> e.message().startsWith("Tarea A2A de "));
        InvestigationEvent started = all.stream().filter(e -> e.type() == EventType.INVESTIGATION_STARTED).findFirst().orElseThrow();
        assertThat(started.payloadJson()).contains("LOCAL").contains("A2A");   // los transportes quedan registrados
    }

    @Test
    void parsesAndValidatesTheApiParameters() {
        assertThat(RunOptions.parse(null, null)).isEqualTo(RunOptions.DEFAULT);
        assertThat(RunOptions.parse("false", "basicas")).isEqualTo(new RunOptions(false, RunOptions.Sources.BASICAS));
        assertThat(RunOptions.parse("TRUE", "TODAS")).isEqualTo(new RunOptions(true, RunOptions.Sources.TODAS));
        assertThat(new RunOptions(null, null).resolved(true, RunOptions.Sources.TODAS)).isEqualTo(new RunOptions(true, RunOptions.Sources.TODAS));
        assertThat(new RunOptions(false, null).resolved(true, RunOptions.Sources.TODAS)).isEqualTo(new RunOptions(false, RunOptions.Sources.TODAS));
        assertThatThrownBy(() -> RunOptions.parse("quizas", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RunOptions.parse(null, "algunas")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theApiRejectsUnknownOptionValues() {
        String id = given().contentType(ContentType.JSON).body("{\"title\":\"Caso API\",\"description\":\"d\"}")
                .post("/api/cases").then().statusCode(201).extract().path("id");
        given().contentType(ContentType.JSON).body("{\"text\":\"hola https://x.example\"}").post("/api/cases/" + id + "/evidences/text").then().statusCode(201);

        given().post("/api/cases/" + id + "/investigations?auditoría=quizas").then().statusCode(400).body("message", containsString("auditoría"));
        given().post("/api/cases/" + id + "/investigations?fuentes=algunas").then().statusCode(400).body("message", containsString("fuentes"));
    }
}
