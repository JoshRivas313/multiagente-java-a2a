package pe.devfest.scam.investigator.tools;

import pe.devfest.scam.contracts.VerificationRecord;

/** Valor devuelto por una herramienta junto con su registro de auditoria. {@code value} es nulo si fallo. */
public record ToolResult<T>(T value, VerificationRecord record) {

    public boolean ok() {
        return record.success();
    }
}
