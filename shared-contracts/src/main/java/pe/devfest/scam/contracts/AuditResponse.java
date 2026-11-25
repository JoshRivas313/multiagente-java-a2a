package pe.devfest.scam.contracts;

import java.util.List;

public record AuditResponse(
        String caseId,
        int round,
        AuditVerdict verdict,
        RiskLevel overallRisk,
        List<Contradiction> contradictions,
        List<VerificationRequestItem> verificationRequests,
        String assessment,
        List<String> limitations,
        String auditor) {

    /** Compatibilidad: respuestas de auditores que no informan su identidad. */
    public AuditResponse(String caseId, int round, AuditVerdict verdict, RiskLevel overallRisk, List<Contradiction> contradictions,
            List<VerificationRequestItem> verificationRequests, String assessment, List<String> limitations) {
        this(caseId, round, verdict, overallRisk, contradictions, verificationRequests, assessment, limitations, null);
    }
}
