package pe.devfest.scam.auditor.react;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import pe.devfest.scam.auditor.contract.ReactStep;

/**
 * Motor ReAct (Decidir -> Ejecutar herramienta -> Observar -> Continuar o finalizar), sin dependencias de framework.
 * El planificador (modelo) solo propone; el ejecutor (herramientas Java) hace y observa; el bucle esta acotado
 * por un numero maximo de pasos y corta las acciones repetidas, por lo que no puede ciclar.
 */
public final class ReactLoop {

    public static final String FINISH = "finish";

    /** Acciones repetidas toleradas antes de cortar el ciclo. */
    static final int MAX_REPEATS = 1;

    /** Decision del modelo: un objetivo operativo breve, la accion (nombre de herramienta o finish) y su objetivo. */
    public record Decision(String objective, String action, String target, String summary) {
        public boolean isFinish() {
            return FINISH.equals(action);
        }
    }

    public record Observation(String text, boolean success) {
    }

    @FunctionalInterface
    public interface Planner {
        /** @return la siguiente decision, o vacio si el modelo no esta disponible o respondio algo inutilizable */
        Optional<Decision> decide(List<ReactStep> history);
    }

    @FunctionalInterface
    public interface Executor {
        Observation execute(String action, String target);
    }

    /** Resultado del bucle. {@code stopReason}: finished | max_steps | repeated_actions | planner_unavailable. */
    public record Outcome(List<ReactStep> steps, boolean finishedByModel, String summary, String stopReason) {
    }

    private ReactLoop() {
    }

    public static Outcome run(String agent, int maxSteps, Planner planner, Executor executor, Clock clock, Consumer<ReactStep> listener) {
        List<ReactStep> history = new ArrayList<>();
        Set<String> done = new HashSet<>();
        int repeats = 0;
        for (int n = 1; n <= maxSteps; n++) {
            Optional<Decision> decision = planner.decide(List.copyOf(history));
            if (decision.isEmpty()) {
                return new Outcome(history, false, null, "planner_unavailable");
            }
            Decision d = decision.get();
            if (d.isFinish()) {
                return new Outcome(history, true, d.summary(), "finished");
            }
            String key = d.action() + "|" + d.target();
            ReactStep step;
            if (!done.add(key)) {
                repeats++;
                step = new ReactStep(n, agent, d.objective(), d.action(), d.target(),
                        "Acción repetida: ya se ejecutó con el mismo objetivo; no se vuelve a ejecutar.", false, 0, ReactStep.ORIGIN_MODEL, clock.instant());
                record(history, step, listener);
                // Un modelo que repite una accion ya hecha esta atascado: cada intento extra cuesta una llamada completa (~4 s en CPU).
                // Se corta al primer repetido y Java completa lo obligatorio que falte (pasos GUARD).
                if (repeats >= MAX_REPEATS) {
                    return new Outcome(history, false, null, "repeated_actions");
                }
                continue;
            }
            step = perform(agent, n, d.objective(), d.action(), d.target(), ReactStep.ORIGIN_MODEL, executor, clock);
            record(history, step, listener);
        }
        return new Outcome(history, false, null, "max_steps");
    }

    /** Ejecuta una accion midiendo su duracion. Una excepcion de la herramienta se convierte en observacion de error. */
    public static ReactStep perform(String agent, int n, String objective, String action, String target, String origin,
            Executor executor, Clock clock) {
        long start = clock.millis();
        Observation obs;
        try {
            obs = executor.execute(action, target);
        } catch (RuntimeException e) {
            obs = new Observation("Error de la herramienta: " + e.getMessage(), false);
        }
        return new ReactStep(n, agent, objective, action, target, obs.text(), obs.success(), clock.millis() - start, origin, clock.instant());
    }

    private static void record(List<ReactStep> history, ReactStep step, Consumer<ReactStep> listener) {
        history.add(step);
        if (listener != null) {
            listener.accept(step);
        }
    }
}
