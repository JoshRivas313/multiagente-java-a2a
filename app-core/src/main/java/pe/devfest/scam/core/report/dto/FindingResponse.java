package pe.devfest.scam.core.report.dto;

import java.time.Instant;
import java.util.List;

import pe.devfest.scam.contracts.SourceReference;
import pe.devfest.scam.contracts.VerificationRecord;
import pe.devfest.scam.core.investigation.model.Finding;

public record FindingResponse(String id, String investigationId, int round, String claimId, String evidenceId, String claimType,
        String subject, String claim, String status, String risk, List<SourceReference> sources, String agent, Instant analyzedAt,
        String explanation, List<String> limitations, List<VerificationRecord> verifications, boolean superseded) {

    public static FindingResponse from(Finding f) {
        return new FindingResponse(f.id(), f.investigationId(), f.round(), f.claimId(), f.evidenceId(), f.claimType().name(), f.subject(),
                f.claim(), f.status().name(), f.risk().name(), f.sources(), f.agent(), f.analyzedAt(), f.explanation(), f.limitations(),
                f.verifications(), f.superseded());
    }
}
