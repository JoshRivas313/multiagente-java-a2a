package pe.devfest.scam.core.evidence.repository;

import java.util.List;
import java.util.Optional;

import pe.devfest.scam.core.evidence.model.Evidence;

public interface EvidenceRepository {

    Evidence save(Evidence evidence);

    Optional<Evidence> findById(String id);

    List<Evidence> findByCase(String caseId);

    void deleteById(String id);
}
