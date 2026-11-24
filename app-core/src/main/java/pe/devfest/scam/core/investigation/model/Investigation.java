package pe.devfest.scam.core.investigation.model;

import java.time.Instant;
import java.util.List;

import pe.devfest.scam.contracts.AuditVerdict;
import pe.devfest.scam.contracts.Contradiction;
import pe.devfest.scam.contracts.RiskLevel;

/**
 * Una ejecucion del flujo multiagente sobre un caso (la inicial o una nueva tras agregar evidencia).
 *
 * @param verdict nulo si la auditoria no pudo ejecutarse
 */
public record Investigation(String id, String caseId, InvestigationStatus status, String trigger, Instant startedAt,
        Instant finishedAt, int rounds, AuditVerdict verdict, RiskLevel overallRisk, String assessment,
        List<String> limitations, List<Contradiction> contradictions, List<String> errors) {

    public static Investigation start(String id, String caseId, String trigger, Instant now) {
        return new Investigation(id, caseId, InvestigationStatus.RUNNING, trigger, now, null, 0, null, RiskLevel.UNKNOWN,
                null, List.of(), List.of(), List.of());
    }

    public Investigation withRounds(int newRounds) {
        return new Investigation(id, caseId, status, trigger, startedAt, finishedAt, newRounds, verdict, overallRisk, assessment,
                limitations, contradictions, errors);
    }

    public Investigation finish(InvestigationStatus newStatus, AuditVerdict newVerdict, RiskLevel risk, String newAssessment,
            List<String> newLimitations, List<Contradiction> newContradictions, List<String> newErrors, Instant now) {
        return new Investigation(id, caseId, newStatus, trigger, startedAt, now, rounds, newVerdict, risk, newAssessment,
                newLimitations, newContradictions, newErrors);
    }
}
