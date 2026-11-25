package pe.devfest.scam.core.verification.service;

import pe.devfest.scam.contracts.ReactStep;

/** Recibe cada paso ReAct en cuanto ocurre (el adaptador A2A lo publica como estado intermedio de la tarea). */
@FunctionalInterface
public interface StepListener {

    StepListener NONE = step -> {
    };

    void onStep(ReactStep step);
}
