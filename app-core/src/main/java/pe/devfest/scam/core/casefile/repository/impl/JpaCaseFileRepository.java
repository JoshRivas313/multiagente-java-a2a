package pe.devfest.scam.core.casefile.repository.impl;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.EntityManager;
import pe.devfest.scam.core.casefile.model.CaseFile;
import pe.devfest.scam.core.casefile.model.CaseStatus;
import pe.devfest.scam.core.casefile.repository.CaseFileRepository;
import pe.devfest.scam.core.casefile.repository.entity.CaseFileEntity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class JpaCaseFileRepository implements CaseFileRepository {

    private final EntityManager em;

    @Autowired
    public JpaCaseFileRepository(EntityManager em) {
        this.em = em;
    }

    @Override
    @Transactional
    public CaseFile save(CaseFile c) {
        CaseFileEntity e = em.find(CaseFileEntity.class, c.id());
        if (e == null) {
            e = new CaseFileEntity();
            e.id = c.id();
        }
        e.title = c.title();
        e.description = c.description();
        e.status = c.status().name();
        e.statusDetail = c.statusDetail();
        e.createdAt = c.createdAt().toEpochMilli();
        e.updatedAt = c.updatedAt().toEpochMilli();
        em.persist(em.contains(e) ? e : em.merge(e));
        return c;
    }

    @Override
    @Transactional
    public Optional<CaseFile> findById(String id) {
        return Optional.ofNullable(em.find(CaseFileEntity.class, id)).map(JpaCaseFileRepository::toModel);
    }

    @Override
    @Transactional
    public List<CaseFile> findRecent(int limit, int offset) {
        return em.createQuery("from CaseFileEntity order by updatedAt desc, id", CaseFileEntity.class)
                .setFirstResult(offset).setMaxResults(limit).getResultList().stream().map(JpaCaseFileRepository::toModel).toList();
    }

    @Override
    @Transactional
    public long count() {
        return em.createQuery("select count(c) from CaseFileEntity c", Long.class).getSingleResult();
    }

    static CaseFile toModel(CaseFileEntity e) {
        return new CaseFile(e.id, e.title, e.description, CaseStatus.valueOf(e.status), e.statusDetail,
                Instant.ofEpochMilli(e.createdAt), Instant.ofEpochMilli(e.updatedAt));
    }

    @Override
    @Transactional
    public void deleteById(String id) {
        em.createQuery("delete from CaseFileEntity c where c.id = :id").setParameter("id", id).executeUpdate();
    }
}
