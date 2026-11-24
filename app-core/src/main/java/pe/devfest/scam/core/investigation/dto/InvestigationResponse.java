package pe.devfest.scam.core.investigation.dto;

import java.time.Instant;
import java.util.List;

import pe.devfest.scam.contracts.Contradiction;
import pe.devfest.scam.core.investigation.model.Investigation;

public record InvestigationResponse(String id, String caseId, String status, String trigger, Instant startedAt, Instant finishedAt,
        int rounds, String verdict, String overallRisk, String assessment, List<String> limitations,
        List<Contradiction> contradictions, List<String> errors) {

    public static InvestigationResponse from(Investigation i) {
        return new InvestigationResponse(i.id(), i.caseId(), i.status().name(), i.trigger(), i.startedAt(), i.finishedAt(), i.rounds(),
                i.verdict() == null ? null : i.verdict().name(), i.overallRisk().name(), i.assessment(), i.limitations(),
                i.contradictions(), i.errors());
    }
}
