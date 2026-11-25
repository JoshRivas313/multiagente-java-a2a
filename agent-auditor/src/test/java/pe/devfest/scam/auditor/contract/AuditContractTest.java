package pe.devfest.scam.auditor.contract;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.devfest.scam.auditor.model.AuditPolicy;

/**
 * Prueba de contrato del lado de Argos contra los JSON de contracts/audit/v1 (los mismos que prueba Rastro Core).
 * El contrato es el JSON: Argos tiene sus propios tipos y no depende de las clases de Core.
 */
class AuditContractTest {

    private static final Path DIR = Path.of("..", "contracts", "audit", "v1");

    private static String example(String name) throws Exception {
        return Files.readString(DIR.resolve(name));
    }

    static Set<String> paths(JsonNode node, String prefix) {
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
    void argosTypesConsumeEveryFieldCoreSends() throws Exception {
        String json = example("audit-request.example.json");

        AuditRequest parsed = Json.read(json, AuditRequest.class);

        assertThat(parsed.findings()).hasSize(1);
        assertThat(parsed.findings().get(0).status()).isEqualTo(VerificationStatus.SUSPICIOUS);
        assertThat(parsed.claims().get(0).type()).isEqualTo(ClaimType.URL);
        // Si Argos no recogiera algun campo del ejemplo, desapareceria al volver a serializar: seria una perdida silenciosa.
        assertThat(paths(Json.mapper().readTree(Json.write(parsed)), "")).isEqualTo(paths(Json.mapper().readTree(json), ""));
    }

    @Test
    void argosAppliesItsPolicyToTheExampleAndAsksForCorroboration() throws Exception {
        AuditRequest parsed = Json.read(example("audit-request.example.json"), AuditRequest.class);

        AuditPolicy.Outcome outcome = AuditPolicy.evaluate(parsed);

        assertThat(outcome.verdict()).isEqualTo(AuditVerdict.NEEDS_MORE_EVIDENCE);
        assertThat(outcome.requests()).hasSize(1);
        assertThat(outcome.requests().get(0).requestedSources()).containsExactly(AgentIds.SRC_ADVISORY);
    }

    @Test
    void everythingArgosEmitsIsDocumentedInTheExampleResponse() throws Exception {
        AuditRequest parsed = Json.read(example("audit-request.example.json"), AuditRequest.class);
        AuditPolicy.Outcome o = AuditPolicy.evaluate(parsed);
        AuditResponse produced = new AuditResponse(parsed.caseId(), parsed.round(), o.verdict(), o.overallRisk(), o.contradictions(), o.requests(),
                "valoracion", o.limitations(), AuditPolicy.IDENTITY);

        Set<String> emitted = paths(Json.mapper().readTree(Json.write(produced)), "");
        Set<String> documented = paths(Json.mapper().readTree(example("audit-response.example.json")), "");

        assertThat(documented).as("el ejemplo documenta todo lo que Argos emite").containsAll(emitted);
    }

    @Test
    void theExampleResponseRoundTripsThroughArgosTypes() throws Exception {
        String json = example("audit-response.example.json");

        AuditResponse parsed = Json.read(json, AuditResponse.class);

        assertThat(parsed.verdict()).isEqualTo(AuditVerdict.NEEDS_MORE_EVIDENCE);
        assertThat(parsed.auditor()).startsWith("argos ");
        assertThat(paths(Json.mapper().readTree(Json.write(parsed)), "")).isEqualTo(paths(Json.mapper().readTree(json), ""));
    }

    @Test
    void argosReportsItsOwnVersionAndPolicyVersion() {
        assertThat(AuditPolicy.IDENTITY).contains(AuditPolicy.AGENT_VERSION).contains(AuditPolicy.POLICY_VERSION);
    }
}
