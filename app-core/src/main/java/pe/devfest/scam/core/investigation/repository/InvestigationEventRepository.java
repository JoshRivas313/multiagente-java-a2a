package pe.devfest.scam.core.investigation.repository;

import java.util.List;

import pe.devfest.scam.core.investigation.model.InvestigationEvent;

public interface InvestigationEventRepository {

    /** Persiste el evento y devuelve una copia con su identificador asignado. */
    InvestigationEvent save(InvestigationEvent event);

    List<InvestigationEvent> findByCase(String caseId);

    void deleteByCase(String caseId);
}
