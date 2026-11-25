package pe.devfest.scam.core.verification.support;

import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Alternative;
import jakarta.inject.Singleton;
import pe.devfest.scam.core.verification.service.ReActPlannerPort;
import pe.devfest.scam.react.ReactLoop.Decision;

/** Sustituye a Gemma como planificador SOLO en pruebas: el guion simula lo que el modelo decidiria. Sin guion = modelo no disponible. */
@Alternative
@Priority(1)
@Singleton
public class FakeReActPlanner implements ReActPlannerPort {

    public final Queue<Decision> script = new ConcurrentLinkedQueue<>();
    public final List<String> prompts = new CopyOnWriteArrayList<>();

    public void reset() {
        script.clear();
        prompts.clear();
    }

    public void then(String action, String claim) {
        script.add(new Decision("objetivo de prueba: " + action, action, claim, null));
    }

    public void finish(String summary) {
        script.add(new Decision("terminar", "finish", "", summary));
    }

    @Override
    public Optional<Decision> decide(String prompt) {
        prompts.add(prompt);
        return Optional.ofNullable(script.poll());
    }
}
