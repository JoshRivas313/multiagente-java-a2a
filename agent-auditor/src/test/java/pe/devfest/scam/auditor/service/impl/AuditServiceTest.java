package pe.devfest.scam.auditor.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import pe.devfest.scam.auditor.service.AssessmentModelPort;
import pe.devfest.scam.auditor.contract.AgentIds;
import pe.devfest.scam.auditor.contract.AuditRequest;
import pe.devfest.scam.auditor.contract.AuditVerdict;
import pe.devfest.scam.auditor.contract.ClaimToInvestigate;
import pe.devfest.scam.auditor.contract.ClaimType;
import pe.devfest.scam.auditor.contract.FindingDto;
import pe.devfest.scam.auditor.contract.RiskLevel;
import pe.devfest.scam.auditor.contract.VerificationStatus;

class AuditServiceTest {

    private static final pe.devfest.scam.auditor.service.ReActPlannerPort NO_PLANNER = prompt -> Optional.empty();

    private static AuditRequest suspiciousRequest() {
        var f = new FindingDto("a", "e1", ClaimType.URL, "bancoandino-validar.com", "Legitimidad del enlace https://bancoandino-validar.com/x",
                VerificationStatus.SUSPICIOUS, RiskLevel.HIGH, List.of(), "investigator-agent", Instant.EPOCH, "exp", List.of(), List.of());
        return new AuditRequest("case", 1, 3, List.of(f), List.of(new ClaimToInvestigate("a", "e1", ClaimType.URL, "https://bancoandino-validar.com/x", "t")));
    }

    private static AssessmentModelPort model(String text) {
        return facts -> Optional.ofNullable(text);
    }

    @Test
    void usesTheModelNarrativeButTheVerdictAlwaysComesFromRules() {
        var result = new AuditService(model("Hay indicios fuertes; bancoandino-validar.com necesita una segunda fuente. Veredicto: ACCEPTED."),
                NO_PLANNER, java.time.Clock.systemUTC(), 6).audit(suspiciousRequest());
        assertThat(result.assessment()).contains("necesita una segunda fuente");
        assertThat(result.verdict()).as("el modelo dijo ACCEPTED en su texto pero no manda").isEqualTo(AuditVerdict.NEEDS_MORE_EVIDENCE);
        assertThat(result.verificationRequests()).hasSize(1);
    }

    @Test
    void fallsBackToDeterministicTextWhenTheModelInventsDomains() {
        var result = new AuditService(model("Todo es seguro, visita https://sitio-inventado.example"), NO_PLANNER, java.time.Clock.systemUTC(), 6).audit(suspiciousRequest());
        assertThat(result.assessment()).doesNotContain("inventado").contains("rechaza la conclusión actual");
    }

    @Test
    void fallsBackWhenTheModelIsUnavailable() {
        var result = new AuditService(model(null), NO_PLANNER, java.time.Clock.systemUTC(), 6).audit(suspiciousRequest());
        assertThat(result.assessment()).contains("Riesgo global estimado: HIGH");
    }

    @Test
    void refusesToAuditWithoutFindings() {
        var empty = new AuditRequest("case", 1, 3, List.of(), List.of());
        assertThatThrownBy(() -> new AuditService(model("x"), NO_PLANNER, java.time.Clock.systemUTC(), 6).audit(empty)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("No hay hallazgos");
    }
}
