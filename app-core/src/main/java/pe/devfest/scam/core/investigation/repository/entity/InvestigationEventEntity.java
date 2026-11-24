package pe.devfest.scam.core.investigation.repository.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "investigation_event")
public class InvestigationEventEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(name = "case_id", nullable = false)
    public String caseId;
    @Column(name = "investigation_id")
    public String investigationId;
    @Column(nullable = false)
    public String type;
    @Column(name = "correlation_id")
    public String correlationId;
    public String agent;
    @Column(nullable = false)
    public String message;
    @Column(name = "payload_json")
    public String payloadJson;
    @Column(nullable = false)
    public long at;
}
