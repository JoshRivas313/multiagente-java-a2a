package pe.devfest.scam.core.investigation.repository.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "verification")
public class VerificationEntity {

    @Id
    public String id;
    @Column(name = "finding_id", nullable = false)
    public String findingId;
    @Column(nullable = false)
    public String tool;
    public String input;
    public String outcome;
    @Column(nullable = false)
    public int success;
    public String detail;
    @Column(nullable = false)
    public long at;
}
