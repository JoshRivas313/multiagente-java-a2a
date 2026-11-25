package pe.devfest.scam.core.config;


/** Configuracion tipada de la aplicacion (prefijo {@code scam}). */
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
