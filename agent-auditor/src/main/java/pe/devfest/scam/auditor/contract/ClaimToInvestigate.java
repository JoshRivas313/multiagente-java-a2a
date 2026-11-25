package pe.devfest.scam.auditor.contract;

public record ClaimToInvestigate(String claimId, String evidenceId, ClaimType type, String value, String text) {
}
