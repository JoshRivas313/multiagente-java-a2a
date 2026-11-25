package pe.devfest.scam.auditor.contract;

import java.time.Instant;

/**
 * Un paso del ciclo ReAct de un agente: objetivo operativo -> herramienta Java -> observacion registrada.
 * No contiene razonamiento privado del modelo: solo lo que se hizo y lo que se observo.
 *
 * @param origin MODEL si el modelo eligio la accion; GUARD si Java la completo porque el modelo no la pidio
 */
public record ReactStep(
        int n,
        String agent,
        String objective,
        String tool,
        String target,
        String observation,
        boolean success,
        long durationMs,
        String origin,
        Instant at) {

    public static final String ORIGIN_MODEL = "MODEL";
    public static final String ORIGIN_GUARD = "GUARD";
}
