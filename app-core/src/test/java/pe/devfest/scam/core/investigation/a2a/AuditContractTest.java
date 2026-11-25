package pe.devfest.scam.core.investigation.a2a;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import pe.devfest.scam.contracts.AuditRequest;
import pe.devfest.scam.contracts.AuditResponse;
import pe.devfest.scam.contracts.AuditVerdict;
import pe.devfest.scam.contracts.Json;
import pe.devfest.scam.contracts.RiskLevel;

/**
 * Prueba de contrato del lado de Rastro Core contra los JSON de contracts/audit/v1 (los mismos que prueba Argos).
 * Core no depende de las clases de Argos: solo del JSON del contrato.
 */
class AuditContractTest {

    private static final Path DIR = Path.of("..", "contracts", "audit", "v1");

    private static String example(String name) throws Exception {
        return Files.readString(DIR.resolve(name));
    }

    private static Set<String> paths(JsonNode node, String prefix) {
        Set<String> out = new LinkedHashSet<>();
        if (node.isObject()) {
            node.fields().forEachRemaining(e -> {
                out.add(prefix + "." + e.getKey());
                out.addAll(paths(e.getValue(), prefix + "." + e.getKey()));
            });
        } else if (node.isArray()) {
            node.forEach(el -> out.addAll(paths(el, prefix + "[]")));
        }
        return out;
    }

    @Test
    void coreTypesConsumeEveryFieldOfTheExampleResponse() throws Exception {
        String json = example("audit-response.example.json");

        AuditResponse parsed = Json.read(json, AuditResponse.class);

        assertThat(parsed.verdict()).isEqualTo(AuditVerdict.NEEDS_MORE_EVIDENCE);
        assertThat(parsed.overallRisk()).isEqualTo(RiskLevel.HIGH);
        assertThat(parsed.verificationRequests().get(0).requestedSources()).containsExactly("ADVISORY_FEED");
        assertThat(parsed.contradictions()).hasSize(1);
        assertThat(parsed.auditor()).as("la identidad del auditor viaja en la respuesta").contains("audit-policy");
        assertThat(paths(Json.mapper().readTree(Json.write(parsed)), "")).isEqualTo(paths(Json.mapper().readTree(json), ""));
    }

    @Test
    void whatCoreSendsIsDocumentedInTheExampleRequest() throws Exception {
        String json = example("audit-request.example.json");
        AuditRequest parsed = Json.read(json, AuditRequest.class);

        Set<String> sent = paths(Json.mapper().readTree(Json.write(parsed)), "");
        Set<String> documented = paths(Json.mapper().readTree(json), "");

        assertThat(parsed.findings()).hasSize(1);
        assertThat(documented).containsAll(sent);
        assertThat(sent).as("Core no pierde ningun campo del ejemplo").isEqualTo(documented);
    }

    @Test
    void aNewerArgosMayAddFieldsWithoutBreakingCore() throws Exception {
        ObjectNode newer = (ObjectNode) Json.mapper().readTree(example("audit-response.example.json"));
        newer.put("campoNuevoDeUnArgosMasReciente", "x");
        ((ObjectNode) newer.get("verificationRequests").get(0)).put("prioridad", 2);

        AuditResponse parsed = Json.read(newer.toString(), AuditResponse.class);

        assertThat(parsed.verdict()).isEqualTo(AuditVerdict.NEEDS_MORE_EVIDENCE);
        assertThat(parsed.verificationRequests()).hasSize(1);
    }

    @Test
    void anOlderArgosWithoutTheOptionalAuditorFieldStillWorks() throws Exception {
        ObjectNode older = (ObjectNode) Json.mapper().readTree(example("audit-response.example.json"));
        older.remove("auditor");

        AuditResponse parsed = Json.read(older.toString(), AuditResponse.class);

        assertThat(parsed.auditor()).isNull();
        assertThat(parsed.verdict()).isEqualTo(AuditVerdict.NEEDS_MORE_EVIDENCE);
    }
}
