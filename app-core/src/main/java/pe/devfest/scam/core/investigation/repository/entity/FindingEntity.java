package pe.devfest.scam.core.investigation.repository.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "finding")
public class FindingEntity {

    @Id
    public String id;
    @Column(name = "investigation_id", nullable = false)
    public String investigationId;
    @Column(name = "case_id", nullable = false)
    public String caseId;
    @Column(nullable = false)
    public int round;
    @Column(name = "claim_id", nullable = false)
    public String claimId;
    @Column(name = "evidence_id")
    public String evidenceId;
    @Column(name = "claim_type", nullable = false)
    public String claimType;
    public String subject;
    @Column(nullable = false)
    public String claim;
    @Column(nullable = false)
    public String status;
    @Column(nullable = false)
    public String risk;
    @Column(name = "sources_json")
    public String sourcesJson;
    @Column(nullable = false)
    public String agent;
    @Column(name = "analyzed_at", nullable = false)
    public long analyzedAt;
    @Column(nullable = false)
    public String explanation;
    @Column(name = "limitations_json")
    public String limitationsJson;
    @Column(nullable = false)
    public int superseded;
}
