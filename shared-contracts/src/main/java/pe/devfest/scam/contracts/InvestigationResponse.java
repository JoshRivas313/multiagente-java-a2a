package pe.devfest.scam.contracts;

import java.util.List;

public record InvestigationResponse(String caseId, int round, List<FindingDto> findings, List<String> sourceCategoriesUsed, String summary) {
}
