package pe.devfest.scam.auditor.service.impl;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import pe.devfest.scam.auditor.service.AuditUseCase;
import pe.devfest.scam.auditor.support.FakeAssessmentModel;
import pe.devfest.scam.auditor.support.FakeReActPlanner;
import pe.devfest.scam.auditor.contract.AgentIds;
import pe.devfest.scam.auditor.contract.AuditRequest;
import pe.devfest.scam.auditor.contract.AuditVerdict;
import pe.devfest.scam.auditor.contract.ClaimToInvestigate;
import pe.devfest.scam.auditor.contract.ClaimType;
import pe.devfest.scam.auditor.contract.FindingDto;
import pe.devfest.scam.auditor.contract.ReactStep;
import pe.devfest.scam.auditor.contract.RiskLevel;
import pe.devfest.scam.auditor.contract.VerificationStatus;

/** ReAct del auditor: el "modelo" (guion) elige comprobaciones y solicitudes; Java ejecuta las reglas reales. */
@SpringBootTest(properties = "agent.public-url=http://127.0.0.1:18083")
class ReactAuditTest {

    private static final String DOMAIN = "bancoandino-validar.com";

    @Autowired AuditUseCase useCase;
    @Autowired FakeReActPlanner planner;
    @Autowired FakeAssessmentModel assessment;

    @BeforeEach
    @AfterEach
    void reset() {
        planner.reset();
    }

    private static FindingDto finding(String id, ClaimType type, VerificationStatus st) {
        return new FindingDto(id, "e1", type, DOMAIN, "claim " + id, st, RiskLevel.HIGH, List.of(), "investigator-agent", Instant.EPOCH, "exp",
                List.of(), List.of());
    }

    private static AuditRequest request(int round, FindingDto... fs) {
        List<FindingDto> list = List.of(fs);
        return new AuditRequest("case", round, 3, list,
                list.stream().map(f -> new ClaimToInvestigate(f.claimId(), f.evidenceId(), f.claimType(), f.subject(), f.claim())).toList());
    }

    @Test
    void modelChoosesChecksAndRequestsAndJavaRulesProduceTheObservations() {
        planner.then("check_contradictions", "");
        planner.then("check_source_coverage", "");
        planner.then("request_verification", "1");
        planner.finish();
        List<ReactStep> steps = new ArrayList<>();

        var result = useCase.audit(request(1, finding("a", ClaimType.URL, VerificationStatus.SUSPICIOUS)), steps::add);

        assertThat(steps).extracting(ReactStep::tool).containsExactly("check_contradictions", "check_source_coverage", "request_verification");
        assertThat(steps).allMatch(s -> s.origin().equals("MODEL") && s.success() && s.agent().equals(AgentIds.AUDITOR));
        assertThat(steps.get(1).observation()).contains("1 hallazgo(s) necesitan verificación adicional").contains("una sola categoría de fuente");
        assertThat(steps.get(2).observation()).contains("registrada");
        assertThat(result.verdict()).isEqualTo(AuditVerdict.NEEDS_MORE_EVIDENCE);
        assertThat(result.verificationRequests()).singleElement().satisfies(r -> assertThat(r.claim().claimId()).isEqualTo("a"));
    }

    @Test
    void contradictionCheckObservesTheRealContradiction() {
        planner.then("check_contradictions", "");
        planner.finish();
        List<ReactStep> steps = new ArrayList<>();

        var result = useCase.audit(request(1, finding("e1-c1", ClaimType.URL, VerificationStatus.REFUTED),
                finding("e2-c4", ClaimType.OFFICIAL_ASSERTION, VerificationStatus.SUSPICIOUS)), steps::add);

        assertThat(steps.get(0).observation()).contains("1 contradicción(es)").contains(DOMAIN + " es oficial");
        assertThat(result.contradictions()).hasSize(1);
    }

    @Test
    void requestingAVerificationTheRulesDoNotJustifyIsRefused() {
        planner.then("check_source_coverage", "");
        planner.then("request_verification", "1");     // el hallazgo ya esta corroborado: no hay nada que pedir
        planner.finish();
        List<ReactStep> steps = new ArrayList<>();
        var corroborated = new FindingDto("a", "e1", ClaimType.URL, DOMAIN, "claim", VerificationStatus.REFUTED, RiskLevel.HIGH, List.of(),
                "investigator-agent", Instant.EPOCH, "exp", List.of(), List.of(new pe.devfest.scam.auditor.contract.VerificationRecord(
                        "AdvisoryFeedTool.lookup", DOMAIN, "Alerta", true, null, Instant.EPOCH)));

        var result = useCase.audit(request(2, corroborated), steps::add);

        assertThat(steps.get(1).success()).isFalse();
        assertThat(steps.get(1).observation()).contains("no requiere verificación adicional");
        assertThat(result.verdict()).isEqualTo(AuditVerdict.ACCEPTED);
        assertThat(result.verificationRequests()).isEmpty();
    }

    @Test
    void javaCompletesMandatoryChecksAndRequestsTheModelForgot() {
        planner.finish();                      // el modelo termina sin hacer nada
        List<ReactStep> steps = new ArrayList<>();

        var result = useCase.audit(request(1, finding("a", ClaimType.URL, VerificationStatus.SUSPICIOUS)), steps::add);

        assertThat(steps).extracting(ReactStep::origin).containsOnly("GUARD");
        assertThat(steps).extracting(ReactStep::tool).containsExactly("check_contradictions", "check_source_coverage", "request_verification");
        assertThat(result.verdict()).isEqualTo(AuditVerdict.NEEDS_MORE_EVIDENCE);
    }

    @Test
    void theVerdictNeverDependsOnWhatTheModelDecides() {
        planner.then("check_contradictions", "");
        planner.finish();                      // ignora cobertura y solicitudes
        var withModelSkipping = useCase.audit(request(1, finding("a", ClaimType.URL, VerificationStatus.SUSPICIOUS)), s -> {
        });
        planner.reset();                       // modelo no disponible
        var withoutModel = useCase.audit(request(1, finding("a", ClaimType.URL, VerificationStatus.SUSPICIOUS)), s -> {
        });
        assertThat(withModelSkipping.verdict()).isEqualTo(withoutModel.verdict()).isEqualTo(AuditVerdict.NEEDS_MORE_EVIDENCE);
        assertThat(withModelSkipping.verificationRequests()).hasSameSizeAs(withoutModel.verificationRequests());
    }

    @Test
    void loopIsBoundedAndInvalidActionsOrTargetsAreHarmless() {
        for (int i = 0; i < 40; i++) {
            planner.then("request_verification", "hallazgo-" + i);
        }
        List<ReactStep> steps = new ArrayList<>();
        useCase.audit(request(1, finding("a", ClaimType.URL, VerificationStatus.SUSPICIOUS)), steps::add);
        assertThat(steps.stream().filter(s -> s.origin().equals("MODEL")).count()).isEqualTo(6);
        assertThat(steps.stream().filter(s -> s.origin().equals("MODEL"))).allMatch(s -> !s.success());
    }

    @Test
    void promptTreatsFindingsAsUntrustedData() {
        planner.finish();
        useCase.audit(request(1, finding("a", ClaimType.URL, VerificationStatus.SUSPICIOUS)), s -> {
        });
        assertThat(planner.prompts.get(0)).contains("DATOS NO CONFIABLES").contains("1. [URL] SUSPICIOUS").contains("ReAct");
        assertThat(assessment.lastFacts).contains("VEREDICTO");
    }
}
