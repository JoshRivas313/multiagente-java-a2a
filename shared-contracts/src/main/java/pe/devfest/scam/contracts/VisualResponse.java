package pe.devfest.scam.contracts;

import java.util.List;

/** Resultado estructurado del agente visual, ya validado por Java. */
public record VisualResponse(
        String evidenceId,
        String extractedText,
        List<String> urls,
        List<String> senders,
        List<String> organizations,
        List<ExtractedClaim> claims,
        String model,
        String notes) {
}
