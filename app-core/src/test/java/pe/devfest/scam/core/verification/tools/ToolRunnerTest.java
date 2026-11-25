package pe.devfest.scam.core.verification.tools;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class ToolRunnerTest {

    private final ToolRunner runner = new ToolRunner(Clock.fixed(Instant.parse("2026-11-23T12:00:00Z"), ZoneOffset.UTC));

    @Test
    void recordsSuccessfulCallsWithTheInjectedClock() {
        var r = runner.run("T", "entrada", () -> 42, v -> "valor " + v);
        assertThat(r.ok()).isTrue();
        assertThat(r.value()).isEqualTo(42);
        assertThat(r.record().tool()).isEqualTo("T");
        assertThat(r.record().input()).isEqualTo("entrada");
        assertThat(r.record().outcome()).isEqualTo("valor 42");
        assertThat(r.record().at()).isEqualTo(Instant.parse("2026-11-23T12:00:00Z"));
    }

    @Test
    void failuresBecomeRecordedErrorsNotExceptions() {
        var r = runner.run("T", "x", () -> {
            throw new IllegalStateException("fuente caida");
        }, Object::toString);
        assertThat(r.ok()).isFalse();
        assertThat(r.value()).isNull();
        assertThat(r.record().outcome()).isEqualTo("ERROR");
        assertThat(r.record().detail()).contains("fuente caida");
    }

    @Test
    void slowToolsAreCutOffAtTheTimeLimit() {
        long start = System.nanoTime();
        var r = runner.run("Lenta", "x", () -> {
            try {
                Thread.sleep(10_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return "tarde";
        }, Object::toString);
        long ms = (System.nanoTime() - start) / 1_000_000;
        assertThat(r.ok()).isFalse();
        assertThat(r.record().detail()).contains("Tiempo limite");
        assertThat(ms).as("corta cerca de los 3 s").isBetween(2_500L, 6_000L);
    }
}
