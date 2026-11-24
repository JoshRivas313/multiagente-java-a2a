package pe.devfest.scam.core.support;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Alternative;
import jakarta.inject.Singleton;
import pe.devfest.scam.core.common.model.DomainException;
import pe.devfest.scam.core.evidence.service.EvidenceService.AnalysisInput;
import pe.devfest.scam.core.investigation.service.SoloModel;

/** DOBLE DE PRUEBA del puerto SoloModel: ejercita el caso de uso sin Ollama. La llamada real se prueba con el script e2e. */
@Alternative
@Priority(1)
@Singleton
public class ScriptedSoloModel implements SoloModel {

    public volatile boolean down;
    public final AtomicInteger calls = new AtomicInteger();
    public volatile AnalysisInput lastInput;

    public void reset() {
        down = false;
        calls.set(0);
        lastInput = null;
    }

    @Override
    public Answer ask(AnalysisInput input, String evidenceName) {
        calls.incrementAndGet();
        lastInput = input;
        if (down) {
            throw DomainException.badGateway("No se pudo conectar con el modelo (Ollama). Verifica que esté en marcha.");
        }
        return new Answer("MEDIUM", "Resumen de prueba de " + evidenceName, List.of("Motivo 1", "Motivo 2"), List.of("Verifica por un canal oficial"), "modelo-de-prueba");
    }
}
