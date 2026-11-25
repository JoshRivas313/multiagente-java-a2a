package pe.devfest.scam.auditor.react;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Optional;
import java.util.Queue;

import org.junit.jupiter.api.Test;

import pe.devfest.scam.auditor.contract.ReactStep;
import pe.devfest.scam.auditor.react.ReactLoop.Decision;
import pe.devfest.scam.auditor.react.ReactLoop.Observation;

class ReactLoopTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-11-23T12:00:00Z"), ZoneOffset.UTC);

    private static ReactLoop.Planner script(Decision... decisions) {
        Queue<Decision> q = new LinkedList<>(List.of(decisions));
        return history -> Optional.ofNullable(q.poll());
    }

    private static Decision act(String action, String target) {
        return new Decision("objetivo de " + action, action, target, null);
    }

    @Test
    void decideExecuteObserveThenFinish() {
        List<String> executed = new ArrayList<>();
        List<ReactStep> streamed = new ArrayList<>();
        var out = ReactLoop.run("agente", 5,
                script(act("inspect", "1"), act("registry", "1"), new Decision("listo", "finish", null, "resumen final")),
                (a, t) -> {
                    executed.add(a + ":" + t);
                    return new Observation("obs " + a, true);
                }, clock, streamed::add);

        assertThat(executed).containsExactly("inspect:1", "registry:1");
        assertThat(out.finishedByModel()).isTrue();
        assertThat(out.stopReason()).isEqualTo("finished");
        assertThat(out.summary()).isEqualTo("resumen final");
        assertThat(out.steps()).extracting(ReactStep::n).containsExactly(1, 2);
        assertThat(out.steps()).allMatch(s -> s.origin().equals(ReactStep.ORIGIN_MODEL) && s.success());
        assertThat(streamed).as("cada paso se notifica en vivo").isEqualTo(out.steps());
    }

    @Test
    void historyIsPassedToThePlannerSoItObservesResults() {
        List<Integer> sizes = new ArrayList<>();
        ReactLoop.Planner planner = history -> {
            sizes.add(history.size());
            return history.isEmpty() ? Optional.of(act("inspect", "1")) : Optional.of(new Decision("fin", "finish", null, "ok"));
        };
        var out = ReactLoop.run("a", 5, planner, (a, t) -> new Observation("visto", true), clock, null);
        assertThat(sizes).containsExactly(0, 1);
        assertThat(out.steps().get(0).observation()).isEqualTo("visto");
    }

    @Test
    void isBoundedByMaxSteps() {
        int[] calls = {0};
        ReactLoop.Planner endless = history -> Optional.of(act("tool" + (calls[0]++), "x")); // acciones siempre distintas
        var out = ReactLoop.run("a", 4, endless, (a, t) -> new Observation("ok", true), clock, null);
        assertThat(out.steps()).hasSize(4);
        assertThat(out.stopReason()).isEqualTo("max_steps");
        assertThat(out.finishedByModel()).isFalse();
    }

    @Test
    void repeatedActionsAreNotReExecutedAndStopTheLoop() {
        int[] executions = {0};
        ReactLoop.Planner stubborn = history -> Optional.of(act("inspect", "1"));
        var out = ReactLoop.run("a", 10, stubborn, (a, t) -> {
            executions[0]++;
            return new Observation("ok", true);
        }, clock, null);
        assertThat(executions[0]).as("la herramienta real solo se ejecuta una vez").isEqualTo(1);
        assertThat(out.stopReason()).isEqualTo("repeated_actions");
        assertThat(out.steps()).as("1 ejecutado + 1 repetido, y se corta").hasSize(2);
        assertThat(out.steps().get(1).success()).isFalse();
        assertThat(out.steps().get(1).observation()).contains("repetida");
    }

    @Test
    void plannerFailureEndsWithoutInventingSteps() {
        var out = ReactLoop.run("a", 5, history -> Optional.empty(), (a, t) -> new Observation("x", true), clock, null);
        assertThat(out.steps()).isEmpty();
        assertThat(out.stopReason()).isEqualTo("planner_unavailable");
    }

    @Test
    void toolExceptionsBecomeFailedObservations() {
        var out = ReactLoop.run("a", 3, script(act("boom", "1"), new Decision("f", "finish", null, "s")), (a, t) -> {
            throw new IllegalStateException("fuente caida");
        }, clock, null);
        assertThat(out.steps().get(0).success()).isFalse();
        assertThat(out.steps().get(0).observation()).contains("fuente caida");
    }

    @Test
    void performRecordsDurationAndOrigin() {
        long[] now = {1000};
        Clock ticking = new Clock() {
            public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
            public Clock withZone(java.time.ZoneId z) { return this; }
            public Instant instant() { return Instant.ofEpochMilli(now[0]); }
            public long millis() { return now[0]; }
        };
        ReactStep s = ReactLoop.perform("a", 7, "obj", "t", "1", ReactStep.ORIGIN_GUARD, (a, t) -> {
            now[0] += 250;
            return new Observation("ok", true);
        }, ticking);
        assertThat(s.durationMs()).isEqualTo(250);
        assertThat(s.origin()).isEqualTo("GUARD");
        assertThat(s.n()).isEqualTo(7);
    }
}
