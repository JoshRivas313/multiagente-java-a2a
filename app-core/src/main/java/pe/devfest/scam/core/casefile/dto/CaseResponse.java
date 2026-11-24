package pe.devfest.scam.core.casefile.dto;

import java.time.Instant;

import pe.devfest.scam.core.casefile.model.CaseFile;

public record CaseResponse(String id, String title, String description, String status, String statusDetail,
        Instant createdAt, Instant updatedAt) {

    public static CaseResponse from(CaseFile c) {
        return new CaseResponse(c.id(), c.title(), c.description(), c.status().name(), c.statusDetail(), c.createdAt(), c.updatedAt());
    }
}
