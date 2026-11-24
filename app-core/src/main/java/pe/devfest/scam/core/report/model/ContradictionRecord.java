package pe.devfest.scam.core.report.model;

import java.time.Instant;
import java.util.List;

/** Contradiccion detectada por el auditor en algun momento; {@code resolved} si la ultima auditoria ya no la reporta. */
public record ContradictionRecord(String id, String subject, String description, List<String> claimIds, Instant detectedAt,
        boolean resolved) {
}
