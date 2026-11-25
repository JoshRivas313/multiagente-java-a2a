package pe.devfest.scam.core.investigation.repository.impl;

import java.time.Instant;
import java.util.List;

import jakarta.persistence.EntityManager;
import pe.devfest.scam.core.investigation.model.EventType;
import pe.devfest.scam.core.investigation.model.InvestigationEvent;
import pe.devfest.scam.core.investigation.repository.InvestigationEventRepository;
import pe.devfest.scam.core.investigation.repository.entity.InvestigationEventEntity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class JpaInvestigationEventRepository implements InvestigationEventRepository {

    private final EntityManager em;

    @Autowired
    public JpaInvestigationEventRepository(EntityManager em) {
        this.em = em;
    }

    @Override
    @Transactional
    public InvestigationEvent save(InvestigationEvent v) {
        InvestigationEventEntity e = new InvestigationEventEntity();
        e.caseId = v.caseId();
        e.investigationId = v.investigationId();
        e.type = v.type().name();
        e.correlationId = v.correlationId();
        e.agent = v.agent();
        e.message = v.message();
        e.payloadJson = v.payloadJson();
        e.at = v.at().toEpochMilli();
        em.persist(e);
        em.flush();
        return toModel(e);
    }

    @Override
    @Transactional
    public List<InvestigationEvent> findByCase(String caseId) {
        return em.createQuery("from InvestigationEventEntity where caseId = :c order by id", InvestigationEventEntity.class)
                .setParameter("c", caseId).getResultList().stream().map(JpaInvestigationEventRepository::toModel).toList();
    }

    static InvestigationEvent toModel(InvestigationEventEntity e) {
        return new InvestigationEvent(e.id, e.caseId, e.investigationId, EventType.valueOf(e.type), e.correlationId, e.agent,
                e.message, e.payloadJson, Instant.ofEpochMilli(e.at));
    }

    @Override
    @Transactional
    public void deleteByCase(String caseId) {
        em.createQuery("delete from InvestigationEventEntity e where e.caseId = :c").setParameter("c", caseId).executeUpdate();
    }
}
