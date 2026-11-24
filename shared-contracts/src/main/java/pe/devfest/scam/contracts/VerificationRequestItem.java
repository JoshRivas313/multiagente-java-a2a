package pe.devfest.scam.contracts;

import java.util.List;

public record VerificationRequestItem(ClaimToInvestigate claim, String reason, List<String> requestedSources) {
}
