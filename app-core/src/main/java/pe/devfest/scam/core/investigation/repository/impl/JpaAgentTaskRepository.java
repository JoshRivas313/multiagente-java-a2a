package pe.devfest.scam.core.investigation.repository.impl;

import java.time.Instant;
import java.util.List;

import jakarta.persistence.EntityManager;
import pe.devfest.scam.core.investigation.model.AgentTask;
import pe.devfest.scam.core.investigation.model.TaskKind;
import pe.devfest.scam.core.investigation.repository.AgentTaskRepository;
import pe.devfest.scam.core.investigation.repository.entity.AgentTaskEntity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class JpaAgentTaskRepository implements AgentTaskRepository {

    private final EntityManager em;

    @Autowired
    public JpaAgentTaskRepository(EntityManager em) {
        this.em = em;
    }

    @Override
    @Transactional
    public AgentTask save(AgentTask t) {
        AgentTaskEntity e = em.find(AgentTaskEntity.class, t.id());
        boolean isNew = e == null;
        if (isNew) {
            e = new AgentTaskEntity();
            e.id = t.id();
        }
        e.investigationId = t.investigationId();
        e.caseId = t.caseId();
        e.agent = t.agent();
        e.kind = t.kind().name();
        e.round = t.round();
        e.state = t.state();
        e.a2aTaskId = t.a2aTaskId();
        e.contextId = t.contextId();
        e.correlationId = t.correlationId();
        e.summary = t.summary();
        e.error = t.error();
        e.createdAt = t.createdAt().toEpochMilli();
        e.updatedAt = t.updatedAt().toEpochMilli();
        if (isNew) {
            em.persist(e);
        }
        return t;
    }

    @Override
    @Transactional
    public List<AgentTask> findByCase(String caseId) {
        return em.createQuery("from AgentTaskEntity where caseId = :c order by createdAt", AgentTaskEntity.class)
                .setParameter("c", caseId).getResultList().stream().map(JpaAgentTaskRepository::toModel).toList();
    }

    static AgentTask toModel(AgentTaskEntity e) {
        return new AgentTask(e.id, e.investigationId, e.caseId, e.agent, TaskKind.valueOf(e.kind), e.round, e.state, e.a2aTaskId,
                e.contextId, e.correlationId, e.summary, e.error, Instant.ofEpochMilli(e.createdAt), Instant.ofEpochMilli(e.updatedAt));
    }

    @Override
    @Transactional
    public void deleteByCase(String caseId) {
        em.createQuery("delete from AgentTaskEntity t where t.caseId = :c").setParameter("c", caseId).executeUpdate();
    }
}
