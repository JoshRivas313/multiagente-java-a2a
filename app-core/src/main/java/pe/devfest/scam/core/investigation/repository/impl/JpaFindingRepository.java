package pe.devfest.scam.core.investigation.repository.impl;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import com.fasterxml.jackson.core.type.TypeReference;

import jakarta.persistence.EntityManager;
import pe.devfest.scam.contracts.ClaimType;
import pe.devfest.scam.contracts.RiskLevel;
import pe.devfest.scam.contracts.SourceReference;
import pe.devfest.scam.contracts.VerificationRecord;
import pe.devfest.scam.contracts.VerificationStatus;
import pe.devfest.scam.core.common.model.Ids;
import pe.devfest.scam.core.investigation.model.Finding;
import pe.devfest.scam.core.investigation.repository.FindingRepository;
import pe.devfest.scam.core.investigation.repository.entity.FindingEntity;
import pe.devfest.scam.core.investigation.repository.entity.VerificationEntity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class JpaFindingRepository implements FindingRepository {

    private final EntityManager em;

    @Autowired
    public JpaFindingRepository(EntityManager em) {
        this.em = em;
    }

    @Override
    @Transactional
    public Finding saveSupersedingPrevious(Finding f) {
        em.createQuery("update FindingEntity set superseded = 1 where caseId = :c and claimId = :k and superseded = 0")
                .setParameter("c", f.caseId()).setParameter("k", f.claimId()).executeUpdate();
        FindingEntity e = new FindingEntity();
        e.id = f.id();
        e.investigationId = f.investigationId();
        e.caseId = f.caseId();
        e.round = f.round();
        e.claimId = f.claimId();
        e.evidenceId = f.evidenceId();
        e.claimType = f.claimType().name();
        e.subject = f.subject();
        e.claim = f.claim();
        e.status = f.status().name();
        e.risk = f.risk().name();
        e.sourcesJson = JsonColumns.write(f.sources());
        e.agent = f.agent();
        e.analyzedAt = f.analyzedAt().toEpochMilli();
        e.explanation = f.explanation();
        e.limitationsJson = JsonColumns.write(f.limitations());
        e.superseded = 0;
        em.persist(e);
        for (VerificationRecord v : f.verifications()) {
            VerificationEntity ve = new VerificationEntity();
            ve.id = Ids.newId();
            ve.findingId = f.id();
            ve.tool = v.tool();
            ve.input = v.input();
            ve.outcome = v.outcome();
            ve.success = v.success() ? 1 : 0;
            ve.detail = v.detail();
            ve.at = v.at().toEpochMilli();
            em.persist(ve);
        }
        return f;
    }

    @Override
    @Transactional
    public List<Finding> findCurrentByCase(String caseId) {
        return load("from FindingEntity where caseId = :c and superseded = 0 order by analyzedAt", caseId);
    }

    @Override
    @Transactional
    public List<Finding> findAllByCase(String caseId) {
        return load("from FindingEntity where caseId = :c order by analyzedAt", caseId);
    }

    @Override
    @Transactional
    public Optional<Finding> findById(String caseId, String findingId) {
        return findAllByCase(caseId).stream().filter(f -> f.id().equals(findingId)).findFirst();
    }

    private List<Finding> load(String jpql, String caseId) {
        List<FindingEntity> entities = em.createQuery(jpql, FindingEntity.class).setParameter("c", caseId).getResultList();
        if (entities.isEmpty()) {
            return List.of();
        }
        List<String> ids = entities.stream().map(e -> e.id).toList();
        Map<String, List<VerificationEntity>> byFinding = em
                .createQuery("from VerificationEntity where findingId in :ids order by at", VerificationEntity.class)
                .setParameter("ids", ids).getResultList().stream().collect(Collectors.groupingBy(v -> v.findingId));
        List<Finding> out = new ArrayList<>();
        for (FindingEntity e : entities) {
            List<VerificationRecord> records = byFinding.getOrDefault(e.id, List.of()).stream()
                    .map(v -> new VerificationRecord(v.tool, v.input, v.outcome, v.success == 1, v.detail, Instant.ofEpochMilli(v.at))).toList();
            out.add(new Finding(e.id, e.investigationId, e.caseId, e.round, e.claimId, e.evidenceId, ClaimType.valueOf(e.claimType),
                    e.subject, e.claim, VerificationStatus.valueOf(e.status), RiskLevel.valueOf(e.risk),
                    JsonColumns.read(e.sourcesJson, new TypeReference<List<SourceReference>>() {
                    }), e.agent, Instant.ofEpochMilli(e.analyzedAt), e.explanation,
                    JsonColumns.read(e.limitationsJson, new TypeReference<List<String>>() {
                    }), records, e.superseded == 1));
        }
        return out;
    }

    @Override
    @Transactional
    public void supersedeByEvidence(String caseId, String evidenceId) {
        em.createQuery("update FindingEntity f set f.superseded = 1 where f.caseId = :c and f.evidenceId = :e")
                .setParameter("c", caseId).setParameter("e", evidenceId).executeUpdate();
    }

    @Override
    @Transactional
    public void deleteByCase(String caseId) {
        em.createQuery("delete from VerificationEntity v where v.findingId in (select f.id from FindingEntity f where f.caseId = :c)")
                .setParameter("c", caseId).executeUpdate();
        em.createQuery("delete from FindingEntity f where f.caseId = :c").setParameter("c", caseId).executeUpdate();
    }
}
