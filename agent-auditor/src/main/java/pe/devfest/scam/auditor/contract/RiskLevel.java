package pe.devfest.scam.auditor.contract;

public enum RiskLevel {
    UNKNOWN, LOW, MEDIUM, HIGH;

    public static RiskLevel max(RiskLevel a, RiskLevel b) {
        return a.ordinal() >= b.ordinal() ? a : b;
    }
}
