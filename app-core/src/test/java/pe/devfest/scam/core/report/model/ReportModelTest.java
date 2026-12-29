package pe.devfest.scam.core.report.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import pe.devfest.scam.contracts.AuditVerdict;
import pe.devfest.scam.contracts.ClaimToInvestigate;
import pe.devfest.scam.contracts.ClaimType;
import pe.devfest.scam.contracts.RiskLevel;
import pe.devfest.scam.contracts.VerificationStatus;
import pe.devfest.scam.core.evidence.model.Evidence;
import pe.devfest.scam.core.evidence.model.EvidenceKind;
import pe.devfest.scam.core.evidence.model.ExtractionStatus;
import pe.devfest.scam.core.investigation.model.Finding;
import pe.devfest.scam.core.investigation.model.Investigation;
import pe.devfest.scam.core.investigation.model.InvestigationStatus;

class ReportModelTest {

    private static final Instant T0 = Instant.parse("2026-11-23T10:00:00Z");

    private static Finding finding(String id, String inv, String claimId, VerificationStatus st, RiskLevel risk, int minute, String why) {
        return new Finding(id, inv, "case", 1, claimId, "ev1", ClaimType.OFFICIAL_ASSERTION, "d.com", "claim " + claimId, st, risk,
                List.of(), "investigator-agent", T0.plusSeconds(minute * 60L), why, List.of(), List.of(), false);
    }

    private static Investigation inv(String id, int minute, RiskLevel risk) {
        return new Investigation(id, "case", InvestigationStatus.COMPLETED, "t", T0.plusSeconds(minute * 60L), T0.plusSeconds(minute * 60L + 30),
                1, AuditVerdict.ACCEPTED, risk, "x", List.of(), List.of(), List.of());
    }

    @Test
    void firstInvestigationReportsReverificationInsideTheRun() {
        List<Finding> history = List.of(
                finding("f1", "i1", "a", VerificationStatus.SUSPICIOUS, RiskLevel.HIGH, 1, "solo una fuente"),
                finding("f2", "i1", "a", VerificationStatus.REFUTED, RiskLevel.HIGH, 2, "alerta CSIRT"));
        List<String> changes = ChangeDetector.detect(List.of(inv("i1", 0, RiskLevel.HIGH)), history);
        assertThat(changes).hasSize(1);
        assertThat(changes.get(0)).contains("reverificada").contains("SUSPICIOUS").contains("REFUTED").contains("alerta CSIRT");
    }

    @Test
    void secondInvestigationExplainsWhatChangedAndWhy() {
        List<Finding> history = List.of(
                finding("f1", "i1", "a", VerificationStatus.SUSPICIOUS, RiskLevel.MEDIUM, 1, "antes"),
                finding("f2", "i2", "a", VerificationStatus.REFUTED, RiskLevel.HIGH, 20, "porque la segunda fuente lo refuta"),
                finding("f3", "i2", "b", VerificationStatus.SUSPICIOUS, RiskLevel.HIGH, 21, "nueva afirmación"));
        List<String> changes = ChangeDetector.detect(List.of(inv("i1", 0, RiskLevel.MEDIUM), inv("i2", 19, RiskLevel.HIGH)), history);
        assertThat(changes).anyMatch(c -> c.contains("riesgo global cambio de MEDIUM a HIGH"));
        assertThat(changes).anyMatch(c -> c.contains("cambio de SUSPICIOUS") && c.contains("a REFUTED") && c.contains("segunda fuente"));
        assertThat(changes).anyMatch(c -> c.startsWith("Nueva afirmación investigada"));
    }

    @Test
    void newClaimCorroboratedInsideTheLatestRunIsReportedOnceWithItsReason() {
        List<Finding> history = List.of(
                finding("f1", "i1", "a", VerificationStatus.REFUTED, RiskLevel.HIGH, 1, "antes"),
                finding("f2", "i2", "b", VerificationStatus.SUSPICIOUS, RiskLevel.HIGH, 20, "solo registro"),
                finding("f3", "i2", "b", VerificationStatus.REFUTED, RiskLevel.HIGH, 21, "la alerta lo refuta"));
        List<String> changes = ChangeDetector.detect(List.of(inv("i1", 0, RiskLevel.HIGH), inv("i2", 19, RiskLevel.HIGH)), history);
        assertThat(changes).hasSize(1);
        assertThat(changes.get(0)).startsWith("Nueva afirmación investigada").contains("paso de SUSPICIOUS a REFUTED").contains("la alerta lo refuta");
    }

    @Test
    void noHistoryMeansNoChanges() {
        assertThat(ChangeDetector.detect(List.of(), List.of())).isEmpty();
    }

    @Test
    void recommendationsNeverClaimCategoricalFraud() {
        for (RiskLevel r : RiskLevel.values()) {
            assertThat(String.join(" ", RecommendationPolicy.recommend(r, AuditVerdict.ACCEPTED, false)).toLowerCase())
                    .doesNotContain("es un fraude").doesNotContain("es una estafa");
        }
        assertThat(RecommendationPolicy.recommend(RiskLevel.HIGH, AuditVerdict.INCONCLUSIVE, true))
                .anyMatch(s -> s.contains("no es definitiva")).anyMatch(s -> s.contains("parcial"));
    }

    @Test
    void graphLinksEvidenceClaimsSubjectsAndContradictions() {
        Evidence ev = new Evidence("ev1", "case", EvidenceKind.IMAGE, "sms.png", "x.png", "image/png", 1, "h", null, null,
                ExtractionStatus.EXTRACTED, T0);
        List<ClaimToInvestigate> claims = List.of(
                new ClaimToInvestigate("ev1-c1", "ev1", ClaimType.URL, "http://d.com/x", "u"),
                new ClaimToInvestigate("ev1-c2", "ev1", ClaimType.OFFICIAL_ASSERTION, "http://d.com/x", "o"));
        List<Finding> current = List.of(
                finding("f1", "i1", "ev1-c1", VerificationStatus.REFUTED, RiskLevel.HIGH, 1, "x"),
                finding("f2", "i1", "ev1-c2", VerificationStatus.SUSPICIOUS, RiskLevel.HIGH, 1, "y"));
        var graph = EvidenceGraphBuilder.build(List.of(ev), claims, current,
                List.of(new ContradictionRecord("k1", "d.com", "desc", List.of("ev1-c2", "ev1-c1"), T0, false)));
        assertThat(graph.nodes()).extracting(GraphNode::type).contains("evidence", "claim", "subject");
        assertThat(graph.edges()).extracting(GraphEdge::kind).contains("contains", "about", "contradiction");
        assertThat(graph.nodes().stream().filter(n -> n.type().equals("subject")).count()).isEqualTo(1);
    }
}
