package pe.devfest.scam.core.evidence.service.impl;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import pe.devfest.scam.core.common.model.DomainException;
import pe.devfest.scam.core.evidence.model.Evidence;
import pe.devfest.scam.core.evidence.service.DemoEvidenceCatalog;
import pe.devfest.scam.core.evidence.service.EvidenceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class DemoEvidenceCatalogImpl implements DemoEvidenceCatalog {

    private static final List<DemoItem> ITEMS = List.of(
            new DemoItem("sms-banco", "SMS bancario sospechoso",
                    "Captura de un mensaje que amenaza con suspender la cuenta y pide validar datos en un enlace.", "01-sms-banco.png"),
            new DemoItem("aviso-oficial", "Comunicado que afirma ser oficial",
                    "Segunda evidencia: un aviso que asegura que el enlace del SMS es el portal oficial (contradice la conclusión inicial).",
                    "02-aviso-oficial.png"));

    private final EvidenceService evidence;

    @Autowired
    public DemoEvidenceCatalogImpl(EvidenceService evidence) {
        this.evidence = evidence;
    }

    @Override
    public List<DemoItem> items() {
        return ITEMS;
    }

    @Override
    public Evidence attach(String caseId, String key) {
        DemoItem item = ITEMS.stream().filter(i -> i.key().equals(key)).findFirst()
                .orElseThrow(() -> DomainException.notFound("No existe esa evidencia de ejemplo."));
        try (InputStream in = getClass().getResourceAsStream("/demo/" + item.fileName())) {
            if (in == null) {
                throw DomainException.notFound("Falta el archivo de la evidencia de ejemplo.");
            }
            return evidence.addFile(caseId, item.fileName(), in.readAllBytes());
        } catch (IOException e) {
            throw DomainException.invalid("No se pudo leer la evidencia de ejemplo.");
        }
    }
}
