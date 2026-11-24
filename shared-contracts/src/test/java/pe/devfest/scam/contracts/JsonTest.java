package pe.devfest.scam.contracts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

class JsonTest {

    @Test
    void contractsRoundTripIncludingInstantsAndEnums() {
        var finding = new FindingDto("c1", "e1", ClaimType.URL, "d.com", "claim", VerificationStatus.REFUTED, RiskLevel.HIGH,
                List.of(new SourceReference("ADVISORY_FEED", "Boletin", "ADV-1")), AgentIds.INVESTIGATOR, Instant.parse("2026-11-23T12:00:00Z"),
                "exp", List.of("limite"), List.of(new VerificationRecord("T", "in", "out", true, null, Instant.parse("2026-11-23T12:00:01Z"))));
        var json = Json.write(new InvestigationResponse("case", 2, List.of(finding), List.of(AgentIds.SRC_REGISTRY), "resumen"));

        assertThat(json).contains("\"status\":\"REFUTED\"").contains("2026-11-23T12:00:00Z").doesNotContain("null");
        var back = Json.read(json, InvestigationResponse.class);
        assertThat(back.findings().get(0)).isEqualTo(finding);
        assertThat(back.round()).isEqualTo(2);
    }

    @Test
    void unknownPropertiesAreIgnoredButInvalidEnumsAreRejected() {
        assertThat(Json.read("{\"claimId\":\"a\",\"evidenceId\":\"e\",\"type\":\"URL\",\"value\":\"v\",\"text\":\"t\",\"extra\":1}", ClaimToInvestigate.class).claimId())
                .isEqualTo("a");
        assertThatThrownBy(() -> Json.read("{\"claimId\":\"a\",\"type\":\"INVENTADO\"}", ClaimToInvestigate.class))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("ClaimToInvestigate");
        assertThatThrownBy(() -> Json.read("no es json", ClaimToInvestigate.class)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void riskLevelsAreOrdered() {
        assertThat(RiskLevel.max(RiskLevel.LOW, RiskLevel.HIGH)).isEqualTo(RiskLevel.HIGH);
        assertThat(RiskLevel.max(RiskLevel.UNKNOWN, RiskLevel.LOW)).isEqualTo(RiskLevel.LOW);
    }
}
