// Inspector A2A: reconstruye, solo con datos reales (tareas y eventos persistidos), que le paso a cada tarea delegada.
// Funcion pura: no toca el DOM ni inventa nada; si un dato no existe, queda null o vacio.

const ms = (iso) => new Date(iso).getTime();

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
      const delegation = own.find((e) => e.type === 'A2A_DELEGATION') || null;
      const base = delegation ? ms(delegation.at) : ms(t.createdAt);
      let prev = base;
      const transitions = own.filter((e) => e.type === 'TASK_UPDATE' && e.payload && e.payload.state).map((e) => {
        const at = ms(e.at);
        const row = { state: e.payload.state, at: e.at, sinceStartMs: at - base, sincePrevMs: at - prev };
        prev = at;
        return row;
      });
      const steps = own.filter((e) => e.type === 'TOOL_CALL' && e.payload).map((e) => ({
        n: e.payload.n, tool: e.payload.tool, target: e.payload.target || null, objective: e.payload.objective || null,
        observation: e.payload.observation || '', success: e.payload.success !== false, origin: e.payload.origin || null,
        durationMs: e.payload.durationMs ?? null, at: e.at,
      }));
      const last = transitions.length ? transitions[transitions.length - 1] : null;
      return {
        task: t,
        delegation,
        transitions,
        steps,
        findings: own.filter((e) => e.type === 'FINDING').length,
        partial: (own.find((e) => e.type === 'PARTIAL_RESULT') || {}).message || null,
        errors: own.filter((e) => e.type === 'ERROR').map((e) => e.message),
        events: own,
        durationMs: last ? last.sinceStartMs : null,
        terminal: last ? last.state : t.state,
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
