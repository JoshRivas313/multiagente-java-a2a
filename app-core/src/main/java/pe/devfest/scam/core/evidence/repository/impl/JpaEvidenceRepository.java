package pe.devfest.scam.core.evidence.repository.impl;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.EntityManager;
import pe.devfest.scam.core.evidence.model.Evidence;
import pe.devfest.scam.core.evidence.model.EvidenceKind;
import pe.devfest.scam.core.evidence.model.ExtractionStatus;
import pe.devfest.scam.core.evidence.repository.EvidenceRepository;
import pe.devfest.scam.core.evidence.repository.entity.EvidenceEntity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class JpaEvidenceRepository implements EvidenceRepository {

    private final EntityManager em;

    @Autowired
    public JpaEvidenceRepository(EntityManager em) {
        this.em = em;
    }

    @Override
    @Transactional
    public Evidence save(Evidence v) {
        EvidenceEntity e = em.find(EvidenceEntity.class, v.id());
        boolean isNew = e == null;
        if (isNew) {
            e = new EvidenceEntity();
            e.id = v.id();
        }
        e.caseId = v.caseId();
        e.kind = v.kind().name();
        e.originalName = v.originalName();
        e.storedName = v.storedName();
        e.mimeType = v.mimeType();
        e.sizeBytes = v.sizeBytes();
        e.sha256 = v.sha256();
        e.textContent = v.textContent();
        e.extractionJson = v.extractionJson();
        e.extractionStatus = v.extractionStatus().name();
        e.addedAt = v.addedAt().toEpochMilli();
        if (isNew) {
            em.persist(e);
        }
        return v;
    }

    @Override
    @Transactional
    public Optional<Evidence> findById(String id) {
        return Optional.ofNullable(em.find(EvidenceEntity.class, id)).map(JpaEvidenceRepository::toModel);
    }

    @Override
    @Transactional
    public List<Evidence> findByCase(String caseId) {
        return em.createQuery("from EvidenceEntity where caseId = :c order by addedAt", EvidenceEntity.class)
                .setParameter("c", caseId).getResultList().stream().map(JpaEvidenceRepository::toModel).toList();
    }

    static Evidence toModel(EvidenceEntity e) {
        return new Evidence(e.id, e.caseId, EvidenceKind.valueOf(e.kind), e.originalName, e.storedName, e.mimeType, e.sizeBytes,
                e.sha256, e.textContent, e.extractionJson, ExtractionStatus.valueOf(e.extractionStatus), Instant.ofEpochMilli(e.addedAt));
    }

    @Override
    @Transactional
    public void deleteById(String id) {
        em.createQuery("delete from EvidenceEntity e where e.id = :id").setParameter("id", id).executeUpdate();
    }
}
