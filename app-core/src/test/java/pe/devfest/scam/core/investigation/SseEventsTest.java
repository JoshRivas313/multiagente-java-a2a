package pe.devfest.scam.core.investigation;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import pe.devfest.scam.contracts.Json;
import pe.devfest.scam.core.casefile.service.CaseFileService;
import pe.devfest.scam.core.evidence.service.EvidenceService;
import pe.devfest.scam.core.investigation.model.EventType;
import pe.devfest.scam.core.investigation.service.EventPublisher;
import pe.devfest.scam.core.investigation.service.InvestigationCoordinator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Verifica que los eventos reales del coordinador llegan por SSE (con correlacion) y que el flujo es per-caso. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SseEventsTest {

    @org.springframework.boot.test.web.server.LocalServerPort int port;

    @Autowired CaseFileService cases;
    @Autowired EvidenceService evidence;
    @Autowired EventPublisher publisher;
    @Autowired InvestigationCoordinator coordinator;
    @Autowired pe.devfest.scam.core.support.ScriptedAgentGateway gateway;

    @org.junit.jupiter.api.BeforeEach
    @org.junit.jupiter.api.AfterEach
    void resetGateway() {
        gateway.reset(); // el doble de prueba es compartido: cada prueba parte de un estado limpio
    }

    private List<String> collect(String caseId, int expectedData, CountDownLatch connected, CountDownLatch done, List<String> sink) {
        Thread t = new Thread(() -> {
            try {
                var conn = (java.net.HttpURLConnection) URI.create("http://127.0.0.1:" + port + "/api/cases/" + caseId + "/events").toURL().openConnection();
                conn.setRequestProperty("Accept", "text/event-stream");
                conn.setReadTimeout(30_000);
                try (var r = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        if (line.startsWith("data:")) {
                            sink.add(line.substring(5).trim());
                            if (sink.size() == 1) {
                                connected.countDown();
                            }
                            if (sink.stream().filter(x -> !x.contains("\"HEARTBEAT\"")).count() >= expectedData) {
                                done.countDown();
                                return;
                            }
                        }
                    }
                }
            } catch (Exception e) {
                sink.add("ERROR " + e);
                connected.countDown();
                done.countDown();
            }
        });
        t.setDaemon(true);
        t.start();
        return sink;
    }

    @Test
    void liveEventsReachSubscribersWithCorrelationIdsAndAreIsolatedPerCase() throws Exception {
        String caseId = cases.create("SSE", "").id();
        String other = cases.create("Otro", "").id();
        List<String> received = new ArrayList<>();
        CountDownLatch connected = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(1);
        collect(caseId, 2, connected, done, received);
        assertThat(connected.await(10, TimeUnit.SECONDS)).as("conexion SSE abierta (primer evento)").isTrue();

        publisher.publish(other, null, EventType.FINDING, "corr-otro", "investigator-agent", "no debe llegar", null);
        publisher.publish(caseId, "inv-1", EventType.A2A_DELEGATION, "inv-1#r1-investigate", "investigator-agent", "Delegacion A2A de prueba", java.util.Map.of("round", 1));
        publisher.publish(caseId, "inv-1", EventType.CONTRADICTION, "inv-1#r1-audit", "auditor-agent", "Contradiccion de prueba", null);

        assertThat(done.await(10, TimeUnit.SECONDS)).as("eventos recibidos: " + received).isTrue();
        assertThat(received.get(0)).contains("HEARTBEAT"); // primer elemento: abre la conexion
        List<String> business = received.stream().filter(s -> !s.contains("\"HEARTBEAT\"")).toList();
        var first = Json.mapper().readTree(business.get(0));
        assertThat(first.get("type").asText()).isEqualTo("A2A_DELEGATION");
        assertThat(first.get("correlationId").asText()).isEqualTo("inv-1#r1-investigate");
        assertThat(first.get("id").asLong()).isPositive();
        assertThat(first.get("payload").get("round").asInt()).isEqualTo(1);
        assertThat(business.get(1)).contains("CONTRADICTION").contains("auditor-agent");
        assertThat(received).noneMatch(s -> s.contains("no debe llegar"));
    }

    @Test
    void realInvestigationEmitsOrderedEventsOverSse() throws Exception {
        String caseId = cases.create("SSE flujo", "").id();
        evidence.addText(caseId, "Valida en https://sse.example/x");
        List<String> received = new java.util.concurrent.CopyOnWriteArrayList<>();
        CountDownLatch connected = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(1);
        collect(caseId, 100, connected, done, received); // se corta a mano
        assertThat(connected.await(10, TimeUnit.SECONDS)).isTrue();

        coordinator.start(caseId, "sse");
        coordinator.awaitIdle(caseId, 60_000);
        Thread.sleep(300);

        List<String> types = received.stream().filter(s -> s.startsWith("{")).map(s -> {
            try {
                return Json.mapper().readTree(s).get("type").asText();
            } catch (Exception e) {
                return "?";
            }
        }).toList();
        types = types.stream().filter(t -> !t.equals("HEARTBEAT")).toList();
        assertThat(types).startsWith("INVESTIGATION_STARTED");
        assertThat(types).contains("TASK_CREATED", "A2A_DELEGATION", "TASK_UPDATE", "PARTIAL_RESULT", "FINDING", "AUDIT_COMPLETED", "REINVESTIGATION_REQUESTED");
        assertThat(types.get(types.size() - 1)).isEqualTo("INVESTIGATION_COMPLETED");
    }
}
