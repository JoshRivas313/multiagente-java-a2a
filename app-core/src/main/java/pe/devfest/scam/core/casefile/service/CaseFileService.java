package pe.devfest.scam.core.casefile.service;

import java.util.List;

import pe.devfest.scam.core.casefile.model.CaseFile;
import pe.devfest.scam.core.casefile.model.CaseStatus;

/** Casos de uso de gestion de casos. */
public interface CaseFileService {

    CaseFile create(String title, String description);

    CaseFile get(String id);

    List<CaseFile> recent(int limit);

    CaseFile changeStatus(String id, CaseStatus status, String detail);

    /** Actualiza la marca de tiempo del caso (p. ej. al agregar evidencia). */
    CaseFile touch(String id);

    /** Elimina el registro del caso (los datos dependientes los limpia quien orquesta el borrado). */
    void delete(String id);
}
