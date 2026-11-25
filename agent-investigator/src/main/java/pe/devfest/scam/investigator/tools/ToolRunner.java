package pe.devfest.scam.investigator.tools;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.function.Supplier;

import pe.devfest.scam.contracts.VerificationRecord;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Ejecuta herramientas con limite de tiempo y deja un registro por cada llamada. */
@Component
public class ToolRunner {

    static final Duration LIMIT = Duration.ofSeconds(3);

    private final Clock clock;

    @Autowired
    public ToolRunner(Clock clock) {
        this.clock = clock;
    }

    public <T> ToolResult<T> run(String tool, String input, Supplier<T> call, Function<T, String> outcome) {
        try {
            T value = CompletableFuture.supplyAsync(call).orTimeout(LIMIT.toMillis(), TimeUnit.MILLISECONDS).join();
            String text = outcome.apply(value);
            return new ToolResult<>(value, new VerificationRecord(tool, input, text, true, null, clock.instant()));
        } catch (CompletionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            String detail = cause instanceof TimeoutException ? "Tiempo limite excedido (" + LIMIT.toSeconds() + " s)" : cause.getMessage();
            return new ToolResult<>(null, new VerificationRecord(tool, input, "ERROR", false, detail, clock.instant()));
        }
    }
}
