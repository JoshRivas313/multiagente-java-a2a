package pe.devfest.scam.core.casefile.service.impl;

import java.time.Clock;
import java.util.List;

import pe.devfest.scam.core.casefile.model.CaseFile;
import pe.devfest.scam.core.casefile.model.CaseStatus;
import pe.devfest.scam.core.casefile.repository.CaseFileRepository;
import pe.devfest.scam.core.casefile.service.CaseFileService;
import pe.devfest.scam.core.common.model.DomainException;
import pe.devfest.scam.core.common.model.Ids;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class CaseFileServiceImpl implements CaseFileService {

    private static final int MAX_PAGE_SIZE = 100;

    private final CaseFileRepository repository;
    private final Clock clock;

    @Autowired
    public CaseFileServiceImpl(CaseFileRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public CaseFile create(String title, String description) {
        return repository.save(CaseFile.open(Ids.newId(), title, description, clock.instant()));
    }

    @Override
    public CaseFile get(String id) {
        return repository.findById(id).orElseThrow(() -> DomainException.notFound("No existe el caso solicitado."));
    }

    @Override
    public List<CaseFile> recent(int limit, int offset) {
        if (limit < 1 || limit > MAX_PAGE_SIZE) {
            throw DomainException.invalid("El parámetro limit debe estar entre 1 y " + MAX_PAGE_SIZE + ".");
        }
        if (offset < 0) {
            throw DomainException.invalid("El parámetro offset no puede ser negativo.");
        }
        return repository.findRecent(limit, offset);
    }

    @Override
    public long count() {
        return repository.count();
    }

    @Override
    public CaseFile changeStatus(String id, CaseStatus status, String detail) {
        return repository.save(get(id).withStatus(status, detail, clock.instant()));
    }

    @Override
    public CaseFile touch(String id) {
        return repository.save(get(id).touched(clock.instant()));
    }

    @Override
    public void delete(String id) {
        get(id);
        repository.deleteById(id);
    }
}
