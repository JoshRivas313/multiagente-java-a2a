package pe.devfest.scam.core.investigation.repository;

import java.util.List;
import java.util.Optional;

import pe.devfest.scam.core.investigation.model.Finding;

public interface FindingRepository {

    /** Guarda el hallazgo (con sus verificaciones) y marca como reemplazados los anteriores de la misma afirmacion. */
    Finding saveSupersedingPrevious(Finding finding);

    /** Hallazgos vigentes (no reemplazados) del caso. */
    List<Finding> findCurrentByCase(String caseId);

    /** Todo el historial, del mas antiguo al mas reciente. */
    List<Finding> findAllByCase(String caseId);

    Optional<Finding> findById(String caseId, String findingId);

    /** Marca como reemplazados los hallazgos vigentes que provienen de una evidencia (ya no forman parte del resultado actual). */
    void supersedeByEvidence(String caseId, String evidenceId);

    /** Borra hallazgos y verificaciones del caso. */
    void deleteByCase(String caseId);
}
