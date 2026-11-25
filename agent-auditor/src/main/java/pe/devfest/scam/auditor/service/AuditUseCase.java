package pe.devfest.scam.auditor.service;

import pe.devfest.scam.auditor.contract.AuditRequest;
import pe.devfest.scam.auditor.contract.AuditResponse;

public interface AuditUseCase {

    /** Audita con un ciclo ReAct acotado; {@code listener} recibe cada paso (accion + observacion) en vivo. */
    AuditResponse audit(AuditRequest request, StepListener listener);

    default AuditResponse audit(AuditRequest request) {
        return audit(request, StepListener.NONE);
    }
}
