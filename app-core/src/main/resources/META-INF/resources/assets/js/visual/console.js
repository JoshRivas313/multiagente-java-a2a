// Consola de mensajes JSON: lista los eventos REALES de la ultima ejecucion tal como los registro el backend.
// Funcion pura (sin DOM). No reconstruye ni adorna nada: `json` es el evento original; `brief` es solo su version en una linea.
import { latestRunEvents } from './model.js';

/** Eventos que viajan entre el coordinador y los agentes (delegacion, estado de la tarea, resultado y auditoria). */
export const A2A_TYPES = new Set(['A2A_DELEGATION', 'TASK_UPDATE', 'PARTIAL_RESULT', 'AUDIT_COMPLETED', 'REINVESTIGATION_REQUESTED', 'CONTRADICTION']);

/** Copia del evento con solo los campos que el backend registra, en un orden estable. */
export function rawEvent(e) {
  return { id: e.id, type: e.type, at: e.at, agent: e.agent ?? null, correlationId: e.correlationId ?? null, message: e.message ?? null, payload: e.payload ?? null };
}

function oneLine(value, max) {
  const t = JSON.stringify(value);
  return t.length > max ? `${t.slice(0, max - 1)}…` : t;
}

/**
 * @param mode 'a2a' (solo mensajes entre agentes) o 'all' (todos los eventos de la ejecucion)
 * @returns lineas {key,id,type,agent,at,brief,json} en orden de llegada, hasta `upTo`.
 */
export function buildConsole(events, upTo = Infinity, mode = 'a2a', maxBrief = 150) {
  const out = [];
  for (const e of latestRunEvents(events || [])) {
    if ((e.id ?? 0) > upTo) break;
    if (mode === 'a2a' && !A2A_TYPES.has(e.type)) continue;
    const raw = rawEvent(e);
    const body = raw.payload != null ? raw.payload : (raw.message != null ? { message: raw.message } : {});
    out.push({ key: `console:${e.id}`, id: e.id, type: e.type, agent: raw.agent, at: raw.at, brief: oneLine(body, maxBrief), json: JSON.stringify(raw, null, 2) });
  }
  return out;
}
