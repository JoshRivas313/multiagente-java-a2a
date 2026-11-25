package pe.devfest.scam.core.verification.service;

import java.util.Optional;

/** Puerto hacia Gemma para redactar el resumen. Nunca decide estados ni fuentes. */
public interface SummaryModelPort {

    /** @return resumen redactado, o vacio si el modelo no esta disponible */
    Optional<String> summarize(String factsText);
}
