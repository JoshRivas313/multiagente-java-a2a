package pe.devfest.scam.core.investigation.repository;

import java.util.List;
import java.util.Optional;

import pe.devfest.scam.core.investigation.model.Investigation;

public interface InvestigationRepository {

    Investigation save(Investigation investigation);

    Optional<Investigation> findById(String id);

    /** Ordenadas de la mas antigua a la mas reciente. */
    List<Investigation> findByCase(String caseId);

    /** Investigaciones que quedaron en ejecucion (p. ej. por un reinicio del proceso). */
    List<Investigation> findRunning();

    void deleteByCase(String caseId);
}
