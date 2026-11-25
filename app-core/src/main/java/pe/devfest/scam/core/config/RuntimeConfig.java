package pe.devfest.scam.core.config;

import java.time.Clock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** El tiempo y la concurrencia siempre se inyectan (nunca {@code Instant.now()}). */
@Configuration
public class RuntimeConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean(name = "investigationExecutor", destroyMethod = "shutdownNow")
    ExecutorService investigationExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }
}
