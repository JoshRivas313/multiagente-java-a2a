package pe.devfest.scam.auditor.contract;

import java.time.Instant;

/** Registro de una llamada a herramienta realizada por el investigador. */
public record VerificationRecord(String tool, String input, String outcome, boolean success, String detail, Instant at) {
}
