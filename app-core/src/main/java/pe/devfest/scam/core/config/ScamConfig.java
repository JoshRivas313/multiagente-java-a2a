package pe.devfest.scam.core.config;

import io.smallrye.config.ConfigMapping;

/** Configuracion tipada de la aplicacion (prefijo {@code scam}). */
@ConfigMapping(prefix = "scam")
public interface ScamConfig {

    Storage storage();

    Limits limits();

    Agents agents();

    Orchestration orchestration();

    interface Storage {
        String directory();
    }

    interface Limits {
        long maxFileBytes();

        int maxTextChars();
    }

    interface Agents {
        String visualUrl();

        String investigatorUrl();

        String auditorUrl();

        int taskTimeoutSeconds();

        int cardTimeoutSeconds();
    }

    interface Orchestration {
        int maxRounds();

        int retries();

        long backoffMillis();
    }
}
