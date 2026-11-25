package pe.devfest.scam.core.investigation.repository.impl;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.core.type.TypeReference;

import jakarta.persistence.EntityManager;
import pe.devfest.scam.contracts.AuditVerdict;
import pe.devfest.scam.contracts.Contradiction;
import pe.devfest.scam.contracts.RiskLevel;
import pe.devfest.scam.core.investigation.model.Investigation;
import pe.devfest.scam.core.investigation.model.InvestigationStatus;
import pe.devfest.scam.core.investigation.repository.InvestigationRepository;
import pe.devfest.scam.core.investigation.repository.entity.InvestigationEntity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class JpaInvestigationRepository implements InvestigationRepository {

    private final EntityManager em;

    @Autowired
    public JpaInvestigationRepository(EntityManager em) {
        this.em = em;
    }

    @Override
    @Transactional
    public Investigation save(Investigation v) {
        InvestigationEntity e = em.find(InvestigationEntity.class, v.id());
        boolean isNew = e == null;
        if (isNew) {
            e = new InvestigationEntity();
            e.id = v.id();
        }
        e.caseId = v.caseId();
        e.status = v.status().name();
        e.triggerReason = v.trigger();
        e.startedAt = v.startedAt().toEpochMilli();
        e.finishedAt = v.finishedAt() == null ? null : v.finishedAt().toEpochMilli();
        e.rounds = v.rounds();
        e.verdict = v.verdict() == null ? null : v.verdict().name();
        e.overallRisk = v.overallRisk().name();
        e.assessment = v.assessment();
        e.limitationsJson = JsonColumns.write(v.limitations());
        e.contradictionsJson = JsonColumns.write(v.contradictions());
        e.errorsJson = JsonColumns.write(v.errors());
        if (isNew) {
            em.persist(e);
        }
        return v;
    }

    @Override
    @Transactional
    public Optional<Investigation> findById(String id) {
        return Optional.ofNullable(em.find(InvestigationEntity.class, id)).map(JpaInvestigationRepository::toModel);
    }

    @Override
    @Transactional
    public List<Investigation> findByCase(String caseId) {
        return em.createQuery("from InvestigationEntity where caseId = :c order by startedAt", InvestigationEntity.class)
                .setParameter("c", caseId).getResultList().stream().map(JpaInvestigationRepository::toModel).toList();
    }

    @Override
    @Transactional
    public List<Investigation> findRunning() {
        return em.createQuery("from InvestigationEntity where status = 'RUNNING'", InvestigationEntity.class)
                .getResultList().stream().map(JpaInvestigationRepository::toModel).toList();
    }

    static Investigation toModel(InvestigationEntity e) {
        return new Investigation(e.id, e.caseId, InvestigationStatus.valueOf(e.status), e.triggerReason, Instant.ofEpochMilli(e.startedAt),
                e.finishedAt == null ? null : Instant.ofEpochMilli(e.finishedAt), e.rounds,
                e.verdict == null ? null : AuditVerdict.valueOf(e.verdict), RiskLevel.valueOf(e.overallRisk), e.assessment,
                JsonColumns.read(e.limitationsJson, new TypeReference<List<String>>() {
                }), JsonColumns.read(e.contradictionsJson, new TypeReference<List<Contradiction>>() {
                }), JsonColumns.read(e.errorsJson, new TypeReference<List<String>>() {
                }));
    }

    @Override
    @Transactional
    public void deleteByCase(String caseId) {
        em.createQuery("delete from InvestigationEntity i where i.caseId = :c").setParameter("c", caseId).executeUpdate();
    }
}
