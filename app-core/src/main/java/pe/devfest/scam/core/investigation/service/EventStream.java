package pe.devfest.scam.core.investigation.service;

import java.util.List;

import io.smallrye.mutiny.Multi;
import pe.devfest.scam.core.investigation.model.InvestigationEvent;

public interface EventStream {

    /** Eventos en vivo del caso (flujo caliente: no repite historial). */
    Multi<InvestigationEvent> stream(String caseId);

    List<InvestigationEvent> history(String caseId);
}
