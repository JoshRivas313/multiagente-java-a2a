package pe.devfest.scam.auditor.contract;

import java.util.List;

/**
 * Peticion al agente auditor.
 *
 * @param findings todos los hallazgos vigentes del caso (ronda actual y anteriores)
 * @param claims   afirmaciones extraidas de las evidencias, para detectar aserciones contradictorias
 */
public record AuditRequest(String caseId, int round, int maxRounds, List<FindingDto> findings, List<ClaimToInvestigate> claims) {
}
