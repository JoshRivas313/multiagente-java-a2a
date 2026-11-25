package pe.devfest.scam.auditor.service;

import pe.devfest.scam.auditor.contract.ReactStep;

/** Recibe cada paso ReAct en cuanto ocurre (el adaptador A2A lo publica como estado intermedio de la tarea). */
@FunctionalInterface
public interface StepListener {

    StepListener NONE = step -> {
    };

    void onStep(ReactStep step);
}
