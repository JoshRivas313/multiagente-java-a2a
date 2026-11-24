package pe.devfest.scam.core.config;

import io.smallrye.config.ConfigMapping;

/** Modelo usado solo por el contraste "una IA sola" (el equipo de agentes configura el suyo en cada agente). */
@ConfigMapping(prefix = "solo-analysis")
public interface SoloConfig {

    String baseUrl();

    String modelId();

    int timeoutSeconds();
}
