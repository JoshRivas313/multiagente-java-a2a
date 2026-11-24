package pe.devfest.scam.contracts;

import java.util.List;

/**
 * Peticion al agente investigador.
 *
 * @param claims           afirmaciones que deben verificarse en esta ronda
 * @param contextClaims    resto de afirmaciones del caso, solo como contexto (ej. organizacion citada)
 * @param requestedSources fuentes autorizadas adicionales (ej. ADVISORY_FEED) pedidas por el auditor
 */
public record InvestigationRequest(
        String caseId,
        int round,
        String reason,
        List<ClaimToInvestigate> claims,
        List<ClaimToInvestigate> contextClaims,
        List<String> requestedSources) {
}
