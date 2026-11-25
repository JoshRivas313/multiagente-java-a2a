// Inspector A2A: reconstruye, solo con datos reales (tareas y eventos persistidos), que le paso a cada tarea delegada.
// Funciones puras: no tocan el DOM ni inventan nada; si un dato no existe, queda null o vacio.

const ms = (iso) => new Date(iso).getTime();

/** Estados de una tarea A2A. Los desconocidos se muestran tal cual llegan (no se asume que todas terminen en COMPLETED). */
export const TASK_STATES = {
  SUBMITTED: { gloss: 'recibida', tone: 'muted', glyph: '○' },
  WORKING: { gloss: 'trabajando', tone: 'info', glyph: '●' },
  INPUT_REQUIRED: { gloss: 'requiere datos', tone: 'warn', glyph: '?' },
  AUTH_REQUIRED: { gloss: 'requiere autorización', tone: 'warn', glyph: '?' },
  COMPLETED: { gloss: 'completada', tone: 'ok', glyph: '✓' },
  FAILED: { gloss: 'falló', tone: 'bad', glyph: '✕' },
  CANCELED: { gloss: 'cancelada', tone: 'warn', glyph: '■' },
  REJECTED: { gloss: 'rechazada', tone: 'bad', glyph: '✕' },
};
export const TERMINAL_STATES = new Set(['COMPLETED', 'FAILED', 'CANCELED', 'REJECTED']);
const norm = (s) => (s === 'CANCELLED' ? 'CANCELED' : s);
export const stateInfo = (s) => TASK_STATES[norm(s)] || { gloss: String(s || 'sin estado').toLowerCase(), tone: 'muted', glyph: '·' };
export const isTerminal = (s) => TERMINAL_STATES.has(norm(s));

/**
 * @param tasks   report.tasks (tareas A2A persistidas por el coordinador)
 * @param events  eventos del caso (cualquier orden)
 * @param investigationId  corrida a inspeccionar (null = todas)
 * @returns una traza por tarea, en orden de creacion
 */
export function buildTraces(tasks, events, investigationId = null) {
  const evs = (events || []).filter((e) => e && e.type !== 'HEARTBEAT').slice().sort((a, b) => (a.id ?? 0) - (b.id ?? 0));
  const byCorrelation = new Map();
  for (const e of evs) {
    if (!e.correlationId) continue;
    if (!byCorrelation.has(e.correlationId)) byCorrelation.set(e.correlationId, []);
    byCorrelation.get(e.correlationId).push(e);
  }
  return (tasks || [])
    .filter((t) => investigationId == null || t.investigationId === investigationId)
    .slice()
    .sort((a, b) => ms(a.createdAt) - ms(b.createdAt))
    .map((t) => {
      const own = byCorrelation.get(t.correlationId) || [];
      const delegation = own.find((e) => e.type === 'A2A_DELEGATION' || e.type === 'LOCAL_CALL') || null;
      // Una llamada interna de Core (LOCAL_CALL) no es una delegacion A2A; la ausencia de dato historico se trata como A2A.
      const transport = delegation && delegation.type === 'LOCAL_CALL' ? 'LOCAL' : 'A2A';
      const base = delegation ? ms(delegation.at) : ms(t.createdAt);
      let prev = base;
      const transitions = own.filter((e) => e.type === 'TASK_UPDATE' && e.payload && e.payload.state).map((e) => {
        const at = ms(e.at);
        const row = { state: norm(e.payload.state), at: e.at, sinceStartMs: at - base, sincePrevMs: at - prev, eventId: e.id };
        prev = at;
        return row;
      });
      const steps = own.filter((e) => e.type === 'TOOL_CALL' && e.payload).map((e) => ({
        n: e.payload.n, tool: e.payload.tool, target: e.payload.target || null, objective: e.payload.objective || null,
        observation: e.payload.observation || '', success: e.payload.success !== false, origin: e.payload.origin || null,
        durationMs: e.payload.durationMs ?? null, at: e.at, eventId: e.id,
      }));
      const last = transitions.length ? transitions[transitions.length - 1] : null;
      const findingList = own.filter((e) => e.type === 'FINDING' && e.payload).map((e) => ({
        subject: e.payload.subject || '', status: e.payload.status || null, risk: e.payload.risk || null, round: e.payload.round ?? null,
      }));
      return {
        task: t,
        transport,
        delegation,
        transitions,
        steps,
        findings: findingList.length,
        findingList,
        partial: (own.find((e) => e.type === 'PARTIAL_RESULT') || {}).message || null,
        errors: own.filter((e) => e.type === 'ERROR').map((e) => e.message),
        events: own,
        durationMs: last ? last.sinceStartMs : null,
        terminal: last ? last.state : norm(t.state),
        open: !(last ? isTerminal(last.state) : isTerminal(t.state)),   // sin estado final registrado (en curso o sin datos)
        usedReact: steps.length > 0,
      };
    });
}

/** Resumen de una corrida: cuantas tareas, cuantas terminaron bien o mal y cuanto tardo cada agente. */
export function summarizeTraces(traces) {
  const byState = (s) => traces.filter((x) => x.task.state === s).length;
  return {
    total: traces.length,
    completed: byState('COMPLETED'),
    failed: byState('FAILED'),
    steps: traces.reduce((n, x) => n + x.steps.length, 0),
    totalMs: traces.reduce((n, x) => n + (x.durationMs || 0), 0),
  };
}

// ---------------------------------------------------------------------------------------------- herramientas Java
const REPEATED = /^acci[oó]n repetida/i;

/**
 * Resultado del control Java sobre un paso. Es independiente del ORIGEN (quien propuso la accion): una repeticion propuesta por
 * Gemma y bloqueada por Java conserva origin MODEL y aqui aparece como "evitada". Se deduce de los campos reales success y
 * observation (el texto de repeticion lo emite el ciclo ReAct).
 */
export function controlOutcome(step) {
  if (step.origin === 'GUARD') {
    return step.success
      ? { key: 'java-completed', label: 'Java la completó', tone: 'ok', detail: 'Verificación obligatoria que el modelo no propuso: Java la ejecutó.' }
      : { key: 'java-failed', label: 'Java la intentó y falló', tone: 'bad', detail: 'Verificación obligatoria completada por Java que terminó con error.' };
  }
  if (!step.success && REPEATED.test(step.observation || '')) {
    return { key: 'blocked-repeat', label: 'Java evitó la repetición', tone: 'warn', detail: 'Gemma propuso una acción ya ejecutada con el mismo objetivo; Java no la repitió.' };
  }
  if (!step.success) return { key: 'rejected', label: 'Rechazada o con error', tone: 'bad', detail: 'Java no pudo ejecutar la herramienta o la rechazó.' };
  return { key: 'executed', label: 'Java la ejecutó', tone: 'ok', detail: 'Gemma la propuso y Java la validó y ejecutó.' };
}

/** Agrupa pasos de la misma herramienta y objetivo conservando el orden real y todas las ejecuciones. */
export function groupSteps(steps) {
  const groups = new Map();
  for (const s of steps) {
    const k = `${s.tool}|${s.target || ''}`;
    if (!groups.has(k)) groups.set(k, { key: k, tool: s.tool, target: s.target, steps: [] });
    groups.get(k).steps.push(s);
  }
  return [...groups.values()].map((g) => {
    const outcomes = {};
    g.steps.forEach((s) => { const o = controlOutcome(s).key; outcomes[o] = (outcomes[o] || 0) + 1; });
    return { ...g, outcomes };
  });
}

// ---------------------------------------------------------------------------------------------- parametros
const PARAM_LABELS = { transport: 'Transporte', claims: 'Afirmaciones a verificar', requestedSources: 'Fuentes solicitadas', evidenceId: 'Evidencia', round: 'Ronda' };

/** Descripcion legible de los parametros registrados en la delegacion (solo claves que existen). */
export function describeParams(payload) {
  if (!payload || typeof payload !== 'object') return [];
  return Object.entries(payload).map(([key, v]) => {
    let value;
    if (Array.isArray(v)) value = v.length ? `${v.length} (${v.slice(0, 3).map(String).join(', ')}${v.length > 3 ? '…' : ''})` : 'ninguna';
    else if (v && typeof v === 'object') value = `${Object.keys(v).length} campos`;
    else value = String(v);
    return { key, label: PARAM_LABELS[key] || key, value };
  });
}

/** Proposito de la tarea tal como lo registro el coordinador (sin el prefijo tecnico). */
export function purposeOf(trace) {
  const m = trace.delegation && trace.delegation.message;
  if (!m) return null;
  const t = m.replace(/^(Delegacion A2A|Llamada interna) a [\w-]+: /, '');
  return t.charAt(0).toUpperCase() + t.slice(1);
}

// ---------------------------------------------------------------------------------------------- reproduccion
/** Pasos reales de una tarea, en el orden en que ocurrieron. Es lo unico que puede animar la reproduccion. */
export function replaySteps(trace) {
  const out = [];
  for (const e of trace.events) {
    if (e.type === 'A2A_DELEGATION' || e.type === 'LOCAL_CALL') out.push({ phase: 'delegate', id: e.id, at: e.at, event: e });
    else if (e.type === 'TASK_UPDATE' && e.payload && e.payload.state) out.push({ phase: 'state', state: norm(e.payload.state), id: e.id, at: e.at, event: e });
    else if (e.type === 'TOOL_CALL') out.push({ phase: 'tool', id: e.id, at: e.at, event: e });
    else if (e.type === 'FINDING') out.push({ phase: 'finding', id: e.id, at: e.at, event: e });
    else if (e.type === 'PARTIAL_RESULT') out.push({ phase: 'result', id: e.id, at: e.at, event: e });
    else if (e.type === 'ERROR') out.push({ phase: 'error', id: e.id, at: e.at, event: e });
  }
  return out;
}

/** Lo que ya ocurrio tras mostrar k pasos: nada de lo posterior se da por hecho. */
export function replayView(steps, k) {
  const shown = steps.slice(0, k);
  const states = shown.filter((s) => s.phase === 'state');
  const state = states.length ? states[states.length - 1].state : null;
  const last = shown.length ? shown[shown.length - 1] : null;
  const delegated = shown.some((s) => s.phase === 'delegate');
  const returned = state != null && isTerminal(state);
  let phase = 'ready';
  if (last) {
    if (returned) phase = 'returning';
    else if (last.phase === 'delegate') phase = 'delegating';
    else if (state === 'SUBMITTED' && last.phase === 'state') phase = 'received';
    else phase = 'working';
  }
  return {
    k, phase, delegated, state, returned,
    statesShown: states.length,
    tools: shown.filter((s) => s.phase === 'tool').length,
    findings: shown.filter((s) => s.phase === 'finding').length,
    result: shown.some((s) => s.phase === 'result') || returned,
    last,
    done: k >= steps.length,
  };
}

/** Pausa entre pasos de la reproduccion: proporcional al tiempo real, acotada para que la demo fluya. */
export function replayDelay(prev, next, reduced = false) {
  if (reduced) return 700;
  if (!prev || !next) return 500;
  const real = ms(next.at) - ms(prev.at);
  return Math.min(1400, Math.max(450, Math.round(real / 4)));
}
