package pe.devfest.scam.core.evidence.service;

import java.util.List;

import pe.devfest.scam.core.evidence.model.Evidence;

/** Evidencias de ejemplo empaquetadas para la demostracion. Se admiten por el mismo camino de validacion que una carga real. */
public interface DemoEvidenceCatalog {

    record DemoItem(String key, String title, String description, String fileName) {
    }

    List<DemoItem> items();

    /** @throws pe.devfest.scam.core.common.model.DomainException si la clave no existe */
    Evidence attach(String caseId, String key);
}
