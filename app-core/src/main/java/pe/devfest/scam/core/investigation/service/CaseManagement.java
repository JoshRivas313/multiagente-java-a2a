package pe.devfest.scam.core.investigation.service;

/** Casos de uso de limpieza: eliminar una evidencia o un caso completo con todo su historial. */
public interface CaseManagement {

    /** Elimina la evidencia; sus hallazgos dejan de ser vigentes. Rechaza el borrado si hay una investigacion en curso. */
    void deleteEvidence(String caseId, String evidenceId);

    /** Elimina el caso, sus evidencias (archivos incluidos), hallazgos, tareas A2A, eventos e investigaciones. */
    void deleteCase(String caseId);
}
