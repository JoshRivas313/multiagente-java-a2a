package pe.devfest.scam.core.investigation.repository.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "agent_task")
public class AgentTaskEntity {

    @Id
    public String id;
    @Column(name = "investigation_id", nullable = false)
    public String investigationId;
    @Column(name = "case_id", nullable = false)
    public String caseId;
    @Column(nullable = false)
    public String agent;
    @Column(nullable = false)
    public String kind;
    @Column(nullable = false)
    public int round;
    @Column(nullable = false)
    public String state;
    @Column(name = "a2a_task_id")
    public String a2aTaskId;
    @Column(name = "context_id")
    public String contextId;
    @Column(name = "correlation_id", nullable = false)
    public String correlationId;
    public String summary;
    public String error;
    @Column(name = "created_at", nullable = false)
    public long createdAt;
    @Column(name = "updated_at", nullable = false)
    public long updatedAt;
}
