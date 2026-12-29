package pe.devfest.scam.core.casefile.repository;

import java.util.List;
import java.util.Optional;

import pe.devfest.scam.core.casefile.model.CaseFile;

/** Puerto de persistencia de casos. */
public interface CaseFileRepository {

    CaseFile save(CaseFile caseFile);

    Optional<CaseFile> findById(String id);

    List<CaseFile> findRecent(int limit, int offset);

    long count();

    void deleteById(String id);
}
