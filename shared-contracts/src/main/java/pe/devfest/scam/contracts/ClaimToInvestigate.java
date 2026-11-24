package pe.devfest.scam.contracts;

public record ClaimToInvestigate(String claimId, String evidenceId, ClaimType type, String value, String text) {
}
