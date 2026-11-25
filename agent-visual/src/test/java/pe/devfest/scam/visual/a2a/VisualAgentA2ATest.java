package pe.devfest.scam.visual.a2a;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Base64;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.a2a.spec.FilePart;
import io.a2a.spec.FileWithBytes;
import io.a2a.spec.TaskState;
import io.a2a.spec.TextPart;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import pe.devfest.scam.contracts.AgentIds;
import pe.devfest.scam.contracts.ClaimType;
import pe.devfest.scam.contracts.Json;
import pe.devfest.scam.contracts.VisualResponse;
import pe.devfest.scam.contracts.VisualRequest;
import pe.devfest.scam.visual.support.A2aTestClient;
import pe.devfest.scam.visual.support.FakeEvidenceModel;

/** Contrato A2A real del agente visual: Agent Card publica y tareas enviadas con el cliente oficial del SDK. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT, properties = {"server.port=18081", "agent.public-url=http://127.0.0.1:18081"})
class VisualAgentA2ATest {

    private static final String URL = "http://127.0.0.1:18081";

    @Autowired FakeEvidenceModel model;

    @BeforeEach
    void reset() {
        model.fail = false;
    }

    @Test
    void publishesAValidAgentCard() throws Exception {
        var card = A2aTestClient.card(URL);
        assertThat(card.name()).isEqualTo("Agente visual");
        assertThat(card.url()).isEqualTo(URL + "/rpc");   // la card anuncia el endpoint JSON-RPC con streaming
        assertThat(card.protocolVersion()).isEqualTo("0.3.0");
        assertThat(card.capabilities().streaming()).isTrue();
        assertThat(card.skills()).extracting(s -> s.id()).containsExactly(AgentIds.SKILL_EXTRACT);
        assertThat(card.defaultInputModes()).contains("image/png");
    }

    @Test
    void extractsEvidenceFromAnImageSentAsAFilePart() throws Exception {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3, 4};
        var request = new VisualRequest("case-1", "ev-1", "sms.png", "image/png", null);

        var task = A2aTestClient.send(URL, List.of(new TextPart(Json.write(request)),
                new FilePart(new FileWithBytes("image/png", "sms.png", Base64.getEncoder().encodeToString(png)))));

        assertThat(task.getStatus().state()).isEqualTo(TaskState.COMPLETED);
        assertThat(model.imageBytesSeen).as("los bytes viajaron por A2A hasta el modelo").isEqualTo(png.length);
        VisualResponse x = Json.read(A2aTestClient.artifactText(task), VisualResponse.class);
        assertThat(x.evidenceId()).isEqualTo("ev-1");
        assertThat(x.urls()).containsExactly("https://bancoandino-validar.com/acceso");
        assertThat(x.claims()).extracting(c -> c.type()).contains(ClaimType.URL, ClaimType.SENDER, ClaimType.ORGANIZATION);
        assertThat(x.model()).isEqualTo("fake-gemma");
        assertThat(task.getArtifacts().get(0).metadata()).containsEntry(AgentIds.META_CORRELATION, "ev-1");
    }

    @Test
    void extractsEvidenceFromPlainText() throws Exception {
        var request = new VisualRequest("case-1", "ev-2", "mensaje.txt", "text/plain", "Valida en https://bancoandino-validar.com/acceso");
        var task = A2aTestClient.send(URL, List.of(new TextPart(Json.write(request))));
        assertThat(task.getStatus().state()).isEqualTo(TaskState.COMPLETED);
        assertThat(Json.read(A2aTestClient.artifactText(task), VisualResponse.class).urls()).isNotEmpty();
    }

    @Test
    void modelFailureEndsTheTaskAsFailedWithAReadableReason() throws Exception {
        model.fail = true;
        var request = new VisualRequest("case-1", "ev-3", "sms.png", "image/png", null);
        var task = A2aTestClient.send(URL, List.of(new TextPart(Json.write(request)),
                new FilePart(new FileWithBytes("image/png", "sms.png", Base64.getEncoder().encodeToString(new byte[] {1, 2})))));

        assertThat(task.getStatus().state()).isEqualTo(TaskState.FAILED);
        assertThat(A2aTestClient.statusText(task)).contains("No se pudo analizar la evidencia").contains("modelo local");
        assertThat(task.getArtifacts()).as("no se inventa ningun resultado").isNullOrEmpty();
    }

    @Test
    void malformedRequestsAreRejectedAsFailedTasks() throws Exception {
        var noText = A2aTestClient.send(URL, List.of(new FilePart(new FileWithBytes("image/png", "x.png", "AQID"))));
        assertThat(noText.getStatus().state()).isEqualTo(TaskState.FAILED);

        var garbage = A2aTestClient.send(URL, List.of(new TextPart("esto no es json")));
        assertThat(garbage.getStatus().state()).isEqualTo(TaskState.FAILED);

        var empty = A2aTestClient.send(URL, List.of(new TextPart(Json.write(new VisualRequest("c", "e", "f", "text/plain", "  ")))));
        assertThat(empty.getStatus().state()).isEqualTo(TaskState.FAILED);
        assertThat(A2aTestClient.statusText(empty)).contains("imagen ni texto");
    }
}
