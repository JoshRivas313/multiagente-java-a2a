package pe.devfest.scam.auditor.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import pe.devfest.scam.auditor.contract.AgentIds;
import pe.devfest.scam.auditor.contract.AuditRequest;
import pe.devfest.scam.auditor.contract.AuditVerdict;
import pe.devfest.scam.auditor.contract.ClaimToInvestigate;
import pe.devfest.scam.auditor.contract.ClaimType;
import pe.devfest.scam.auditor.contract.FindingDto;
import pe.devfest.scam.auditor.contract.RiskLevel;
import pe.devfest.scam.auditor.contract.VerificationRecord;
import pe.devfest.scam.auditor.contract.VerificationStatus;

/** Reglas deterministas del auditor: contradicciones, evidencia insuficiente, limite de rondas. */
class AuditPolicyTest {

    private static final Instant T = Instant.parse("2026-11-23T12:00:00Z");
    private static final String DOMAIN = "bancoandino-validar.com";

    private static FindingDto finding(String id, ClaimType type, String subject, VerificationStatus st, RiskLevel risk, boolean advisoryConsulted) {
        List<VerificationRecord> records = new ArrayList<>();
        records.add(new VerificationRecord("DomainInspectionTool", subject, "x", true, null, T));
        if (advisoryConsulted) {
            records.add(new VerificationRecord("AdvisoryFeedTool.lookup", subject, "Alerta", true, null, T));
        }
        return new FindingDto(id, "ev-" + id, type, subject, "claim " + id, st, risk, List.of(), "investigator-agent", T, "exp", List.of(), records);
    }

    private static List<ClaimToInvestigate> claimsFor(List<FindingDto> fs) {
        return fs.stream().map(f -> new ClaimToInvestigate(f.claimId(), f.evidenceId(), f.claimType(), f.subject(), f.claim())).toList();
    }

    private static AuditRequest request(int round, int max, FindingDto... fs) {
        List<FindingDto> list = List.of(fs);
        return new AuditRequest("case", round, max, list, claimsFor(list));
    }

    @Test
    void rejectsAHighRiskConclusionThatRestsOnASingleSourceCategory() {
        var f = finding("a", ClaimType.URL, DOMAIN, VerificationStatus.SUSPICIOUS, RiskLevel.HIGH, false);
        var o = AuditPolicy.evaluate(request(1, 3, f));

        assertThat(o.verdict()).isEqualTo(AuditVerdict.NEEDS_MORE_EVIDENCE);
        assertThat(o.requests()).singleElement().satisfies(r -> {
            assertThat(r.claim().claimId()).isEqualTo("a");
            assertThat(r.requestedSources()).containsExactly(AgentIds.SRC_ADVISORY);
            assertThat(r.reason()).contains("una sola categoria de fuente");
        });
        assertThat(o.overallRisk()).isEqualTo(RiskLevel.HIGH);
    }

    @Test
    void acceptsOnceTheIndependentSourceWasConsulted() {
        var f = finding("a", ClaimType.URL, DOMAIN, VerificationStatus.REFUTED, RiskLevel.HIGH, true);
        var o = AuditPolicy.evaluate(request(2, 3, f));
        assertThat(o.verdict()).isEqualTo(AuditVerdict.ACCEPTED);
        assertThat(o.requests()).isEmpty();
        assertThat(o.contradictions()).isEmpty();
        assertThat(o.limitations()).anyMatch(l -> l.contains("locales y controladas"));
    }

    @Test
    void doesNotAskTwiceForTheSameSourceEvenIfStillSuspicious() {
        var f = finding("a", ClaimType.URL, DOMAIN, VerificationStatus.SUSPICIOUS, RiskLevel.HIGH, true);
        assertThat(AuditPolicy.evaluate(request(2, 3, f)).requests()).isEmpty();
    }

    @Test
    void unverifiableLinksRequestTheSecondSource() {
        var f = finding("a", ClaimType.URL, "panaderia-lola.com", VerificationStatus.UNVERIFIABLE, RiskLevel.UNKNOWN, false);
        var o = AuditPolicy.evaluate(request(1, 3, f));
        assertThat(o.verdict()).isEqualTo(AuditVerdict.NEEDS_MORE_EVIDENCE);
        assertThat(o.requests().get(0).reason()).contains("No hay fuente");
    }

    @Test
    void behaviourPatternsAloneNeverTriggerNewVerifications() {
        var f = finding("u", ClaimType.URGENCY, "URGENCY", VerificationStatus.SUSPICIOUS, RiskLevel.MEDIUM, false);
        assertThat(AuditPolicy.evaluate(request(1, 3, f)).verdict()).isEqualTo(AuditVerdict.ACCEPTED);
    }

    @Test
    void detectsAnAssertionThatContradictsEarlierVerifiedFindings() {
        // Evidencia previa: dominio REFUTED (2 fuentes). Evidencia nueva: afirma que es oficial, solo verificada con el registro.
        var earlier = finding("ev1-c1", ClaimType.URL, DOMAIN, VerificationStatus.REFUTED, RiskLevel.HIGH, true);
        var earlier2 = finding("ev1-c9", ClaimType.URL, DOMAIN, VerificationStatus.SUSPICIOUS, RiskLevel.HIGH, true);
        var assertion = finding("ev2-c4", ClaimType.OFFICIAL_ASSERTION, DOMAIN, VerificationStatus.SUSPICIOUS, RiskLevel.HIGH, false);

        var o = AuditPolicy.evaluate(request(1, 3, earlier, earlier2, assertion));

        assertThat(o.contradictions()).singleElement().satisfies(k -> {
            assertThat(k.subject()).isEqualTo(DOMAIN);
            assertThat(k.claimIds()).containsExactly("ev2-c4", "ev1-c1", "ev1-c9");
            assertThat(k.description()).contains("afirma que " + DOMAIN + " es oficial").contains("REFUTED");
        });
        assertThat(o.verdict()).isEqualTo(AuditVerdict.NEEDS_MORE_EVIDENCE);
        assertThat(o.requests()).singleElement().satisfies(r -> {
            assertThat(r.claim().claimId()).isEqualTo("ev2-c4");
            assertThat(r.reason()).contains("contradice");
        });
    }

    @Test
    void contradictionIsResolvedOnceTheAssertionItselfIsRefuted() {
        var earlier = finding("ev1-c1", ClaimType.URL, DOMAIN, VerificationStatus.REFUTED, RiskLevel.HIGH, true);
        var refutedAssertion = finding("ev2-c4", ClaimType.OFFICIAL_ASSERTION, DOMAIN, VerificationStatus.REFUTED, RiskLevel.HIGH, true);
        var o = AuditPolicy.evaluate(request(2, 3, earlier, refutedAssertion));
        assertThat(o.contradictions()).isEmpty();
        assertThat(o.verdict()).isEqualTo(AuditVerdict.ACCEPTED);
    }

    @Test
    void flagsADomainThatIsBothConfirmedAndSuspicious() {
        var ok = finding("a", ClaimType.URL, "x.com", VerificationStatus.CONFIRMED, RiskLevel.LOW, true);
        var bad = finding("b", ClaimType.URL, "x.com", VerificationStatus.SUSPICIOUS, RiskLevel.HIGH, true);
        var o = AuditPolicy.evaluate(request(1, 3, ok, bad));
        assertThat(o.contradictions()).singleElement().satisfies(k -> assertThat(k.description()).contains("confirmado").contains("SUSPICIOUS"));
        assertThat(o.verdict()).as("sin fuente nueva disponible, queda no concluyente").isEqualTo(AuditVerdict.INCONCLUSIVE);
    }

    @Test
    void contradictionIsDetectedWhateverTheOrderOfTheIds() {
        // El hallazgo confirmado tiene el ID MAYOR: antes el par solo se detectaba si el confirmado tenia el ID menor.
        var suspicious = finding("a-sospechoso", ClaimType.URL, "x.com", VerificationStatus.SUSPICIOUS, RiskLevel.HIGH, true);
        var confirmed = finding("z-confirmado", ClaimType.URL, "x.com", VerificationStatus.CONFIRMED, RiskLevel.LOW, true);
        var o = AuditPolicy.evaluate(request(1, 3, suspicious, confirmed));
        assertThat(o.contradictions()).singleElement().satisfies(k -> {
            assertThat(k.claimIds()).containsExactly("z-confirmado", "a-sospechoso");
            assertThat(k.description()).contains("confirmado").contains("SUSPICIOUS");
        });
    }

    @Test
    void aFailedAdvisoryLookupDoesNotCountAsCorroboration() {
        // El boletin se intento consultar pero fallo (tiempo agotado): no es una segunda fuente, asi que Argos sigue pidiendola.
        var failed = new FindingDto("a", "ev-a", ClaimType.URL, DOMAIN, "claim a", VerificationStatus.SUSPICIOUS, RiskLevel.HIGH, List.of(),
                "investigator-agent", T, "exp", List.of(), List.of(new VerificationRecord("DomainInspectionTool", DOMAIN, "x", true, null, T),
                        new VerificationRecord("AdvisoryFeedTool.lookup", DOMAIN, "ERROR", false, "tiempo agotado", T)));
        var o = AuditPolicy.evaluate(request(1, 3, failed));
        assertThat(o.verdict()).isEqualTo(AuditVerdict.NEEDS_MORE_EVIDENCE);
        assertThat(o.requests()).singleElement().satisfies(r -> assertThat(r.requestedSources()).containsExactly(AgentIds.SRC_ADVISORY));
    }

    @Test
    void roundLimitTurnsARejectionIntoAnInconclusiveVerdict() {
        var f = finding("a", ClaimType.URL, DOMAIN, VerificationStatus.SUSPICIOUS, RiskLevel.HIGH, false);
        var o = AuditPolicy.evaluate(request(3, 3, f));
        assertThat(o.verdict()).isEqualTo(AuditVerdict.INCONCLUSIVE);
        assertThat(o.limitations()).anyMatch(l -> l.contains("limite de 3 rondas"));
    }

    @Test
    void overallRiskIsTheHighestFindingRiskAndUnknownWhenNothingIsKnown() {
        var low = finding("a", ClaimType.URL, "ok.pe", VerificationStatus.CONFIRMED, RiskLevel.LOW, true);
        var unk = finding("o", ClaimType.ORGANIZATION, "Banco", VerificationStatus.UNVERIFIABLE, RiskLevel.UNKNOWN, false);
        assertThat(AuditPolicy.evaluate(request(1, 3, low, unk)).overallRisk()).isEqualTo(RiskLevel.LOW);
        assertThat(AuditPolicy.evaluate(request(1, 3, unk)).overallRisk()).isEqualTo(RiskLevel.UNKNOWN);
    }

    @Test
    void neverStatesCategoricalFraudInLimitations() {
        var f = finding("a", ClaimType.URL, DOMAIN, VerificationStatus.REFUTED, RiskLevel.HIGH, true);
        assertThat(AuditPolicy.evaluate(request(1, 3, f)).limitations()).anyMatch(l -> l.contains("determinacion legal de fraude"));
    }
}
