package pe.devfest.scam.auditor.contract;

import java.util.List;

public record VerificationRequestItem(ClaimToInvestigate claim, String reason, List<String> requestedSources) {
}
