package pe.devfest.scam.core.verification.service;

import pe.devfest.scam.contracts.InvestigationRequest;
import pe.devfest.scam.contracts.InvestigationResponse;

public interface ClaimInvestigationUseCase {

    /** Investiga con un ciclo ReAct acotado; {@code listener} recibe cada paso (accion + observacion) en vivo. */
    InvestigationResponse investigate(InvestigationRequest request, StepListener listener);

    default InvestigationResponse investigate(InvestigationRequest request) {
        return investigate(request, StepListener.NONE);
    }
}
