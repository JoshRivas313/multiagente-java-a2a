package pe.devfest.scam.core.verification.service;

import java.util.Optional;

import pe.devfest.scam.react.ReactLoop;

/** Puerto hacia Gemma: dado el prompt ReAct devuelve la siguiente accion elegida, o vacio si no hay respuesta valida. */
public interface ReActPlannerPort {

    Optional<ReactLoop.Decision> decide(String prompt);
}
