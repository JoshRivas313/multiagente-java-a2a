package pe.devfest.scam.core.config;


/** Valores por defecto de la ejecucion de una investigacion (cada ejecucion puede sobreescribirlos por la API). */
public interface InvestigationConfig {

    /** Si el resultado pasa por el auditor independiente (Argos, A2A). */
    boolean audit();

    /** {@code todas}: se consultan todas las fuentes desde la ronda 1; {@code basicas}: el boletin solo si lo pide el auditor. */
    String sources();
}
