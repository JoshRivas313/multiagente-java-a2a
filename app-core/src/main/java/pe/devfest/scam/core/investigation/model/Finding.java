package pe.devfest.scam.core.investigation.model;

import java.time.Instant;
import java.util.List;

import pe.devfest.scam.contracts.ClaimType;
import pe.devfest.scam.contracts.RiskLevel;
import pe.devfest.scam.contracts.SourceReference;
import pe.devfest.scam.contracts.VerificationRecord;
import pe.devfest.scam.contracts.VerificationStatus;

/**
 * Hallazgo vigente o historico sobre una afirmacion. Cuando se vuelve a verificar la misma afirmacion se crea un
 * hallazgo nuevo y el anterior queda {@code superseded}, conservando el historial.
 */
public record Finding(String id, String investigationId, String caseId, int round, String claimId, String evidenceId,
        ClaimType claimType, String subject, String claim, VerificationStatus status, RiskLevel risk,
        List<SourceReference> sources, String agent, Instant analyzedAt, String explanation, List<String> limitations,
        List<VerificationRecord> verifications, boolean superseded) {

    public Finding asSuperseded() {
        return new Finding(id, investigationId, caseId, round, claimId, evidenceId, claimType, subject, claim, status, risk,
                sources, agent, analyzedAt, explanation, limitations, verifications, true);
    }
}
