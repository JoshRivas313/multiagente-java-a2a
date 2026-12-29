// Libro "Gemma propone, Java ejecuta": convierte los eventos TOOL_CALL REALES de la ultima ejecucion en filas que muestran
// quien decidio cada accion y que hizo Java con ella. Funcion pura (sin DOM): no inventa nada; si un dato falta, queda vacio.
//
// Origen de cada paso (campo `origin` de ReactStep):
//   MODEL -> Gemma eligio la accion. Java la ejecuta (executed), la rechaza por repetida (rejected) o falla (failed).
//   GUARD -> Gemma no la pidio y Java la completo para no dejar una verificacion sin hacer (completed).
import { latestRunEvents, roundOf } from './model.js';
import { rawEvent, buildConsole } from './console.js';

export const KINDS = {
  executed: { label: 'Java la ejecutó', tone: 'ok' },
  rejected: { label: 'Java la rechazó: ya estaba hecha', tone: 'warn' },
  failed: { label: 'Java la ejecutó y falló', tone: 'bad' },
  completed: { label: 'Java la completó por su cuenta', tone: 'info' },
};

/** Clasifica un paso ReAct segun quien lo decidio y que paso al ejecutarlo. */
export function classifyStep(payload) {
  if (payload.origin === 'GUARD') return 'completed';
  if (payload.success === false) return /repetida/i.test(payload.observation || '') ? 'rejected' : 'failed';
  return 'executed';
}

/** @returns filas {key,id,agent,round,n,tool,target,objective,observation,durationMs,kind,at} en orden de llegada, hasta `upTo`. */
export function buildLedger(events, upTo = Infinity) {
  const rows = [];
  for (const e of latestRunEvents(events || [])) {
    if ((e.id ?? 0) > upTo) break;
    const p = e.payload;
    if (e.type !== 'TOOL_CALL' || !p || !p.tool) continue;
    rows.push({
      key: `ledger:${e.id}`,
      id: e.id,
      agent: e.agent || p.agent || null,
      round: roundOf(e),
      n: p.n ?? null,
      tool: p.tool,
      target: p.target ?? '',
      objective: p.objective || '',
      observation: p.observation || '',
      durationMs: p.durationMs || 0,
      kind: classifyStep(p),
      at: e.at || p.at || null,
      raw: rawEvent(e),                              // el evento tal como lo registro el backend (para "Ver JSON")
    });
  }
  return rows;
}

/** Totales para la franja superior. `proposed` = lo que Gemma pidio (todo lo que no es GUARD). */
export function summarizeLedger(rows) {
  const c = { proposed: 0, executed: 0, rejected: 0, failed: 0, completed: 0 };
  for (const r of rows) {
    c[r.kind] += 1;
    if (r.kind !== 'completed') c.proposed += 1;
  }
  return c;
}

/**
 * Linea de tiempo unica: pasos Java (TOOL_CALL) y, si se pide, los mensajes A2A entre agentes, ordenados por llegada.
 * @returns items {item:'step', ...fila} | {item:'msg', ...linea de consola}
 */
export function buildTimeline(events, upTo = Infinity, withMessages = true) {
  const items = buildLedger(events, upTo).map((r) => ({ ...r, item: 'step' }));
  if (withMessages) items.push(...buildConsole(events, upTo, 'a2a').map((l) => ({ ...l, item: 'msg' })));
  return items.sort((a, b) => (a.id ?? 0) - (b.id ?? 0));
}

/** Frase que resume el reparto de trabajo. Solo usa los totales reales de `summarizeLedger`. */
export function headline(c) {
  if (!c.proposed && !c.completed) return 'Aún no hay pasos.';
  const pasos = (n) => `${n} ${n === 1 ? 'paso' : 'pasos'}`;
  const partes = [`ejecutó ${c.executed}`];
  if (c.rejected) partes.push(`frenó ${c.rejected}`);
  if (c.failed) partes.push(`${c.failed} ${c.failed === 1 ? 'falló' : 'fallaron'}`);
  const lista = partes.length > 1 ? `${partes.slice(0, -1).join(', ')} y ${partes.at(-1)}` : partes[0];
  let t = c.proposed ? `Gemma pidió ${pasos(c.proposed)}: Java ${lista}.` : 'Gemma no pidió ningún paso.';
  if (c.completed) t += ` ${c.proposed ? 'Además completó' : 'Java completó'} ${c.completed} que Gemma no pidió.`;
  return t;
}
