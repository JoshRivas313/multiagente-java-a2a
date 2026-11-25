package pe.devfest.scam.core.config;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

/** Valores por defecto de la ejecucion de una investigacion (cada ejecucion puede sobreescribirlos por la API). */
@ConfigMapping(prefix = "investigation")
public interface InvestigationConfig {

    /** Si el resultado pasa por el auditor independiente (Argos, A2A). */
    @WithDefault("true")
    boolean audit();

    /** {@code todas}: se consultan todas las fuentes desde la ronda 1; {@code basicas}: el boletin solo si lo pide el auditor. */
    @WithDefault("todas")
    String sources();

    /** {@code true}: la extraccion y el investigador corren dentro de Core; {@code false}: por A2A como en la arquitectura original. */
    @WithDefault("true")
    boolean localAgents();
}
