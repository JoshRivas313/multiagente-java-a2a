package pe.devfest.scam.auditor.contract;

import java.time.Instant;
import java.util.List;

public record FindingDto(
        String claimId,
        String evidenceId,
        ClaimType claimType,
        String subject,
        String claim,
        VerificationStatus status,
        RiskLevel risk,
        List<SourceReference> sources,
        String agent,
        Instant analyzedAt,
        String explanation,
        List<String> limitations,
        List<VerificationRecord> verifications) {
}
