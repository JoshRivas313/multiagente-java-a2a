package pe.devfest.scam.core.casefile.repository.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "case_file")
public class CaseFileEntity {

    @Id
    public String id;
    @Column(nullable = false)
    public String title;
    @Column(nullable = false)
    public String description;
    @Column(nullable = false)
    public String status;
    @Column(name = "status_detail")
    public String statusDetail;
    @Column(name = "created_at", nullable = false)
    public long createdAt;
    @Column(name = "updated_at", nullable = false)
    public long updatedAt;
}
