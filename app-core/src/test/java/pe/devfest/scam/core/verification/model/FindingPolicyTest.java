package pe.devfest.scam.core.verification.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import pe.devfest.scam.contracts.ClaimType;
import pe.devfest.scam.contracts.RiskLevel;
import pe.devfest.scam.contracts.VerificationStatus;
import pe.devfest.scam.core.verification.model.DomainAnalyzer.Lookalike;

/** Principio: solo una fuente autorizada confirma o refuta; la heuristica solo sospecha; sin fuente se declara no verificable. */
class FindingPolicyTest {

    private static final OrganizationRecord BANK = new OrganizationRecord("Banco Andino", List.of("BANCO ANDINO"), List.of("bancoandino.pe"), List.of("BANCOANDINO", "7070"));
    private static final AdvisoryEntry ADV = new AdvisoryEntry("ADV-1", "bancoandino-validar.com", "DOMAIN", "dominio reportado por phishing", "2026-11-10", "CSIRT-DEMO");

    private static HostAnalysis host(String url) {
        return DomainAnalyzer.analyze(url);
    }

    @Test
    void officialDomainIsConfirmedWithLowRiskButCarriesCaveats() {
        Verdict v = FindingPolicy.url(host("https://www.bancoandino.pe/validar"), Optional.of(BANK), Lookalike.NONE, Optional.empty(), false);
        assertThat(v.status()).isEqualTo(VerificationStatus.CONFIRMED);
        assertThat(v.risk()).isEqualTo(RiskLevel.LOW);
        assertThat(v.explanation()).contains("no prueba que el mensaje");
        assertThat(v.limitations()).isNotEmpty();
    }

    @Test
    void lookalikeWithoutIndependentSourceIsOnlySuspiciousAndAdmitsItNeedsCorroboration() {
        var h = host("https://bancoandino-validar.com/acceso");
        Verdict v = FindingPolicy.url(h, Optional.empty(), DomainAnalyzer.lookalike(h, List.of("bancoandino.pe")), Optional.empty(), false);
        assertThat(v.status()).isEqualTo(VerificationStatus.SUSPICIOUS);   // nunca REFUTED sin fuente
        assertThat(v.risk()).isEqualTo(RiskLevel.HIGH);
        assertThat(v.limitations()).anyMatch(l -> l.contains("corroboracion independiente"));
    }

    @Test
    void advisoryHitRefutesLegitimacyAndCitesTheSource() {
        var h = host("https://bancoandino-validar.com/acceso");
        Verdict v = FindingPolicy.url(h, Optional.empty(), Lookalike.EMBEDS_OFFICIAL_NAME, Optional.of(ADV), true);
        assertThat(v.status()).isEqualTo(VerificationStatus.REFUTED);
        assertThat(v.explanation()).contains("CSIRT-DEMO").contains("ADV-1");
    }

    @Test
    void unknownCleanLookingDomainIsUnverifiableNotSafe() {
        Verdict v = FindingPolicy.url(host("https://panaderia-lola.com"), Optional.empty(), Lookalike.NONE, Optional.empty(), true);
        assertThat(v.status()).isEqualTo(VerificationStatus.UNVERIFIABLE);
        assertThat(v.risk()).isEqualTo(RiskLevel.UNKNOWN);
        assertThat(v.explanation()).contains("no se puede afirmar");
    }

    @Test
    void internalTargetsAreFlaggedAndNeverQueried() {
        Verdict v = FindingPolicy.url(host("http://169.254.169.254/latest"), Optional.empty(), Lookalike.NONE, Optional.empty(), false);
        assertThat(v.status()).isEqualTo(VerificationStatus.SUSPICIOUS);
        assertThat(v.limitations()).anyMatch(l -> l.contains("ninguna conexion"));
    }

    @Test
    void heuristicSignalsAloneNeverExceedSuspicious() {
        for (String url : List.of("http://192.0.2.10/x", "https://bit.ly/abc", "https://pagos.top/x", "http://sitio.example")) {
            var h = host(url);
            Verdict v = FindingPolicy.url(h, Optional.empty(), Lookalike.NONE, Optional.empty(), false);
            assertThat(v.status()).as(url).isIn(VerificationStatus.SUSPICIOUS, VerificationStatus.UNVERIFIABLE);
        }
    }

    @Test
    void senderVerdicts() {
        assertThat(FindingPolicy.sender("BANCOANDINO", List.of(BANK), true).status()).isEqualTo(VerificationStatus.CONFIRMED);
        Verdict foreign = FindingPolicy.sender("+51 912 345 678", List.of(BANK), false);
        assertThat(foreign.status()).isEqualTo(VerificationStatus.SUSPICIOUS);
        assertThat(foreign.limitations()).anyMatch(l -> l.contains("puede estar incompleto"));
        assertThat(FindingPolicy.sender("+51 912 345 678", List.of(), false).status()).isEqualTo(VerificationStatus.UNVERIFIABLE);
    }

    @Test
    void officialAssertionIsRefutedOnlyWithAnIndependentSource() {
        var h = host("https://bancoandino-validar.com/acceso");
        Verdict firstPass = FindingPolicy.officialAssertion(h, Optional.empty(), Optional.empty(), true, false);
        assertThat(firstPass.status()).isEqualTo(VerificationStatus.SUSPICIOUS);
        assertThat(firstPass.explanation()).contains("mismo dominio").contains("no es una fuente independiente");

        Verdict secondPass = FindingPolicy.officialAssertion(h, Optional.empty(), Optional.of(ADV), true, true);
        assertThat(secondPass.status()).isEqualTo(VerificationStatus.REFUTED);
        assertThat(secondPass.explanation()).contains("refutada");

        assertThat(FindingPolicy.officialAssertion(host("https://bancoandino.pe"), Optional.of(BANK), Optional.empty(), false, false).status())
                .isEqualTo(VerificationStatus.CONFIRMED);
    }

    @Test
    void behaviourPatternsAreIndicatorsNotProof() {
        for (ClaimType t : List.of(ClaimType.URGENCY, ClaimType.CREDENTIAL_REQUEST, ClaimType.PAYMENT_REQUEST)) {
            Verdict v = FindingPolicy.pattern(t);
            assertThat(v.status()).isEqualTo(VerificationStatus.SUSPICIOUS);
            assertThat(v.risk()).isEqualTo(RiskLevel.MEDIUM);
            assertThat(v.limitations()).anyMatch(l -> l.contains("no una prueba"));
        }
        assertThat(FindingPolicy.unsupported(ClaimType.OTHER).status()).isEqualTo(VerificationStatus.UNVERIFIABLE);
    }
}
