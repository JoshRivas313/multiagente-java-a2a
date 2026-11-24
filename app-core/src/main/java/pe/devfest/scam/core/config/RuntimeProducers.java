package pe.devfest.scam.core.config;

import java.time.Clock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Disposes;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Named;

/** Productores CDI: el tiempo y la concurrencia siempre se inyectan (nunca {@code Instant.now()}). */
@ApplicationScoped
public class RuntimeProducers {

    @Produces
    @ApplicationScoped
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Produces
    @ApplicationScoped
    @Named("investigationExecutor")
    public ExecutorService investigationExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }

    public void close(@Disposes @Named("investigationExecutor") ExecutorService executor) {
        executor.shutdownNow();
    }
}
