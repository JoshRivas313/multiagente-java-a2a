package pe.devfest.scam.core.casefile.model;

import java.time.Instant;

import pe.devfest.scam.core.common.model.DomainException;

/** Caso de investigacion. Inmutable: los cambios producen una copia. */
public record CaseFile(String id, String title, String description, CaseStatus status, String statusDetail,
        Instant createdAt, Instant updatedAt) {

    public static final int MAX_TITLE = 120;
    public static final int MAX_DESCRIPTION = 2000;

    public static CaseFile open(String id, String title, String description, Instant now) {
        String t = title == null ? "" : title.trim();
        String d = description == null ? "" : description.trim();
        if (t.isEmpty()) {
            throw DomainException.invalid("El caso necesita un titulo.");
        }
        if (t.length() > MAX_TITLE) {
            throw DomainException.invalid("El titulo no puede superar " + MAX_TITLE + " caracteres.");
        }
        if (d.length() > MAX_DESCRIPTION) {
            throw DomainException.invalid("La descripcion no puede superar " + MAX_DESCRIPTION + " caracteres.");
        }
        return new CaseFile(id, t, d, CaseStatus.OPEN, null, now, now);
    }

    public CaseFile withStatus(CaseStatus newStatus, String detail, Instant now) {
        return new CaseFile(id, title, description, newStatus, detail, createdAt, now);
    }

    public CaseFile touched(Instant now) {
        return new CaseFile(id, title, description, status, statusDetail, createdAt, now);
    }
}
