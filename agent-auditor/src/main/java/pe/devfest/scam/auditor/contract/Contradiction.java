package pe.devfest.scam.auditor.contract;

import java.util.List;

public record Contradiction(String id, String subject, List<String> claimIds, String description) {
}
