package pe.devfest.scam.core.verification.model;

import java.util.List;

import pe.devfest.scam.contracts.RiskLevel;
import pe.devfest.scam.contracts.VerificationStatus;

public record Verdict(VerificationStatus status, RiskLevel risk, String explanation, List<String> limitations) {
}
