package pe.devfest.scam.core.config;


/** Modelo usado solo por el contraste "una IA sola" (el equipo de agentes configura el suyo en cada agente). */
public interface SoloConfig {

    String baseUrl();

    String modelId();

    int timeoutSeconds();
}
