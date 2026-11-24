package pe.devfest.scam.core.investigation.repository.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "investigation")
public class InvestigationEntity {

    @Id
    public String id;
    @Column(name = "case_id", nullable = false)
    public String caseId;
    @Column(nullable = false)
    public String status;
    @Column(name = "trigger_reason", nullable = false)
    public String triggerReason;
    @Column(name = "started_at", nullable = false)
    public long startedAt;
    @Column(name = "finished_at")
    public Long finishedAt;
    @Column(nullable = false)
    public int rounds;
    public String verdict;
    @Column(name = "overall_risk", nullable = false)
    public String overallRisk;
    public String assessment;
    @Column(name = "limitations_json")
    public String limitationsJson;
    @Column(name = "contradictions_json")
    public String contradictionsJson;
    @Column(name = "errors_json")
    public String errorsJson;
}
