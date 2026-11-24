package pe.devfest.scam.core.evidence.repository.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

@Entity
@Table(name = "evidence")
public class EvidenceEntity {

    @Id
    public String id;
    @Column(name = "case_id", nullable = false)
    public String caseId;
    @Column(nullable = false)
    public String kind;
    @Column(name = "original_name", nullable = false)
    public String originalName;
    @Column(name = "stored_name")
    public String storedName;
    @Column(name = "mime_type", nullable = false)
    public String mimeType;
    @Column(name = "size_bytes", nullable = false)
    public long sizeBytes;
    @Column(nullable = false)
    public String sha256;
    @Column(name = "text_content")
    public String textContent;
    @Column(name = "extraction_json")
    public String extractionJson;
    @Column(name = "extraction_status", nullable = false)
    public String extractionStatus;
    @Column(name = "added_at", nullable = false)
    public long addedAt;
}
