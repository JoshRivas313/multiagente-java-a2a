// Comparar ejecuciones: metricas reales de cada corrida de un mismo caso (tiempos, pasos Java, hallazgos, veredicto).
// Funcion pura sobre report.investigations + report.tasks + eventos. No inventa: si no hay datos, devuelve vacio/null.
import { buildTraces } from './a2a.js';

const AGENTS = ['visual-agent', 'investigator-agent', 'auditor-agent'];
const ms = (iso) => (iso ? new Date(iso).getTime() : null);

/** @returns una entrada por ejecucion, en orden cronologico. */
export function buildRuns(investigations, tasks, events) {
  const evs = (events || []).filter((e) => e && e.type !== 'HEARTBEAT');
  return (investigations || []).slice().sort((a, b) => ms(a.startedAt) - ms(b.startedAt)).map((inv, i) => {
    const traces = buildTraces(tasks, evs, inv.id);
    const own = evs.filter((e) => e.investigationId === inv.id);
    const agents = Object.fromEntries(AGENTS.map((id) => {
      const mine = traces.filter((t) => t.task.agent === id);
      const calls = own.filter((e) => e.type === 'TOOL_CALL' && e.agent === id && e.payload);
      return [id, {
        tasks: mine.length,
        ms: mine.reduce((n, t) => n + (t.durationMs || 0), 0),
        steps: calls.length,
        guard: calls.filter((e) => e.payload.origin === 'GUARD').length,
      }];
    }));
    // Hallazgo vigente de cada afirmacion = el de la ultima ronda en que se evaluo.
    const latest = new Map();
    for (const e of own.filter((x) => x.type === 'FINDING' && x.payload)) {
      const prev = latest.get(e.payload.claimId);
      if (!prev || (e.payload.round ?? 0) >= (prev.payload.round ?? 0)) latest.set(e.payload.claimId, e);
    }
    // Nombre de la evidencia: sale del mensaje de delegacion al agente visual (no se inventa; null si no consta).
    const del = own.find((e) => e.type === 'A2A_DELEGATION' && e.agent === 'visual-agent');
    const evidence = del && /"([^"]+)"\s*$/.test(del.message || '') ? del.message.match(/"([^"]+)"\s*$/)[1] : null;
    const findings = [...latest.values()].map((e) => ({ subject: e.payload.subject || '', status: e.payload.status, risk: e.payload.risk, round: e.payload.round ?? null }));
    return {
      index: i + 1,
      id: inv.id,
      status: inv.status,
      verdict: inv.verdict || null,
      risk: inv.overallRisk || null,
      rounds: inv.rounds ?? null,
      durationMs: inv.startedAt && inv.finishedAt ? ms(inv.finishedAt) - ms(inv.startedAt) : null,
      startedAt: inv.startedAt,
      evidence,
      agents,
      steps: AGENTS.reduce((n, id) => n + agents[id].steps, 0),
      guard: AGENTS.reduce((n, id) => n + agents[id].guard, 0),
      findings,
      errors: inv.errors || [],
    };
  });
}

const key = (f) => `${(f.subject || '').trim().toLowerCase()}|${f.status}`;

/** Diferencias entre dos ejecuciones (a = referencia, b = comparada). Todo calculado, nada interpretado. */
export function diffRuns(a, b) {
  const ka = new Map(a.findings.map((f) => [key(f), f]));
  const kb = new Map(b.findings.map((f) => [key(f), f]));
  const both = [...ka.keys()].filter((k) => kb.has(k));
  return {
    sameEvidence: a.evidence != null && a.evidence === b.evidence,
    sameRisk: a.risk === b.risk,
    sameVerdict: a.verdict === b.verdict,
    durationDeltaMs: a.durationMs != null && b.durationMs != null ? b.durationMs - a.durationMs : null,
    stepsDelta: b.steps - a.steps,
    guardDelta: b.guard - a.guard,
    roundsDelta: a.rounds != null && b.rounds != null ? b.rounds - a.rounds : null,
    common: both.map((k) => ka.get(k)),
    onlyA: [...ka.keys()].filter((k) => !kb.has(k)).map((k) => ka.get(k)),
    onlyB: [...kb.keys()].filter((k) => !ka.has(k)).map((k) => kb.get(k)),
  };
}

/**
 * Datos del equipo para contrastarlos con "una IA sola" (ultima ejecucion terminada). Todo medido: fuentes distintas consultadas
 * por los hallazgos, pasos Java, veredicto de la auditoria. Devuelve null si no hay ejecucion terminada.
 */
export function teamContrast(runs, findings) {
  const done = (runs || []).filter((r) => r.status !== 'RUNNING' && r.risk);
  const run = done.length ? done[done.length - 1] : null;
  if (!run) return null;
  const mine = (findings || []).filter((f) => f.investigationId === run.id);
  const sources = new Set(mine.flatMap((f) => (f.sources || []).map((s) => s.sourceId)));
  return { run, risk: run.risk, verdict: run.verdict, durationMs: run.durationMs, evidence: run.evidence, findings: mine.length,
    sources: sources.size, steps: run.steps, guard: run.guard, rounds: run.rounds };
}
