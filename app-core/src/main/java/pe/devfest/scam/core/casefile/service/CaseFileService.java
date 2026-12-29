package pe.devfest.scam.core.casefile.service;

import java.util.List;

import pe.devfest.scam.core.casefile.model.CaseFile;
import pe.devfest.scam.core.casefile.model.CaseStatus;

/** Casos de uso de gestion de casos. */
public interface CaseFileService {

    CaseFile create(String title, String description);

    CaseFile get(String id);

    /** Pagina de casos, del mas reciente al mas antiguo ({@code limit} de 1 a 100, {@code offset} desde 0). */
    List<CaseFile> recent(int limit, int offset);

    long count();

    CaseFile changeStatus(String id, CaseStatus status, String detail);

    /** Actualiza la marca de tiempo del caso (p. ej. al agregar evidencia). */
    CaseFile touch(String id);

    /** Elimina el registro del caso (los datos dependientes los limpia quien orquesta el borrado). */
    void delete(String id);
}
