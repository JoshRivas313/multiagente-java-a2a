package pe.devfest.scam.auditor.contract;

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
}
