package pe.devfest.scam.auditor.service;

import java.util.Optional;

/** Puerto hacia Gemma para redactar la valoracion. Nunca decide veredicto, riesgo ni solicitudes. */
public interface AssessmentModelPort {

    Optional<String> write(String factsText);
}
