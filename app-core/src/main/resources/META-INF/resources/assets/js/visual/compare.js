// Comparar ejecuciones: metricas reales de cada corrida de un mismo caso (tiempos, pasos Java, hallazgos, veredicto).
// Funcion pura sobre report.investigations + report.tasks + eventos. No inventa: si no hay datos, devuelve vacio/null.
import { buildTraces, controlOutcome } from './a2a.js';

const AGENTS = ['visual-agent', 'investigator-agent', 'auditor-agent'];
const ms = (iso) => (iso ? new Date(iso).getTime() : null);

/** @returns una entrada por ejecucion, en orden cronologico. */
export function buildRuns(investigations, tasks, events) {
  const evs = (events || []).filter((e) => e && e.type !== 'HEARTBEAT');
  const runs = (investigations || []).slice().sort((a, b) => ms(a.startedAt) - ms(b.startedAt)).map((inv, i) => {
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
    // Decisiones: quien propuso cada paso (MODEL = Gemma, GUARD = Java) y cuantas repeticiones evito Java. Solo lo registrado.
    const calls = own.filter((e) => e.type === 'TOOL_CALL' && e.payload);
    const modelSteps = calls.filter((e) => e.payload.origin === 'MODEL').length;
    const blocked = calls.filter((e) => controlOutcome({ origin: e.payload.origin, success: e.payload.success !== false, observation: e.payload.observation || '' }).key === 'blocked-repeat').length;
    // Nombre de la evidencia: sale del mensaje de delegacion al agente visual (no se inventa; null si no consta).
    const del = own.find((e) => (e.type === 'A2A_DELEGATION' || e.type === 'LOCAL_CALL') && e.agent === 'visual-agent');
    const evidence = del && /"([^"]+)"\s*$/.test(del.message || '') ? del.message.match(/"([^"]+)"\s*$/)[1] : null;
    const evidenceId = del && del.payload && del.payload.evidenceId ? del.payload.evidenceId : null;
    // Configuracion con la que corrio (la registra el coordinador al iniciar). Las ejecuciones anteriores no la tienen: eran la arquitectura original.
    const startedEvt = own.find((e) => e.type === 'INVESTIGATION_STARTED');
    const sp = (startedEvt && startedEvt.payload) || {};
    const config = { audit: sp.audit ?? null, sources: sp.sources ?? null };
    const auditEvts = own.filter((e) => e.type === 'AUDIT_COMPLETED' && e.payload && e.payload.auditor);
    const auditor = auditEvts.length ? auditEvts[auditEvts.length - 1].payload.auditor : null;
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
      evidenceId,
      config,
      auditor,
      reaudit: !own.some((e) => e.type === 'FINDING') && own.some((e) => e.type === 'AUDIT_COMPLETED'),
      findingsRunId: inv.id,
      modelSteps,
      blocked,
      assessment: inv.assessment || null,
      limitations: inv.limitations || [],
      agents,
      steps: AGENTS.reduce((n, id) => n + agents[id].steps, 0),
      guard: AGENTS.reduce((n, id) => n + agents[id].guard, 0),
      findings,
      errors: inv.errors || [],
    };
  });
  // Una reauditoria (sin llamadas de extraccion ni hallazgos propios) audita el expediente y la evidencia de la ejecucion anterior: se hereda
  // para no mostrarla como si hubiera perdido los hallazgos o no supiera que evidencia uso.
  let prev = null;
  for (const r of runs) {
    if (prev && !r.evidence && !r.evidenceId) { r.evidence = prev.evidence; r.evidenceId = prev.evidenceId; r.evidenceInherited = true; }
    if (prev && r.reaudit && r.findings.length === 0) { r.findings = prev.findings; r.findingsRunId = prev.findingsRunId; r.findingsInherited = true; }
    prev = r;
  }
  return runs;
}

/**
 * Que tan comparables son dos ejecuciones segun su evidencia: 'same' (mismo id), 'same-name' (mismo nombre pero cargadas por separado,
 * no se puede confirmar que sean identicas), 'different' o 'unknown'. La configuracion del modelo no se registra por ejecucion.
 */
export function evidenceMatch(a, b) {
  const known = (x) => x.evidence || x.evidenceId;
  if (!known(a) || !known(b)) return 'unknown';
  if (a.evidenceId && b.evidenceId) {
    if (a.evidenceId === b.evidenceId) return 'same';
    return a.evidence && a.evidence === b.evidence ? 'same-name' : 'different';
  }
  if (a.evidence && b.evidence) return a.evidence === b.evidence ? 'same-name' : 'different';
  return 'unknown';
}

/** Etiqueta legible de la configuracion de una ejecucion. */
export function configLabel(run) {
  const c = run.config || {};
  if (c.audit === false) return 'Investigador (sin auditor)';
  if (c.audit === true) return `Investigador + Argos (A2A) · fuentes ${c.sources === 'BASICAS' ? 'básicas' : 'todas'}`;
  return 'Arquitectura original (agentes A2A)';
}

const key = (f) => `${(f.subject || '').trim().toLowerCase()}|${f.status}`;

/** Diferencias entre dos ejecuciones (a = referencia, b = comparada). Todo calculado, nada interpretado. */
export function diffRuns(a, b) {
  const ka = new Map(a.findings.map((f) => [key(f), f]));
  const kb = new Map(b.findings.map((f) => [key(f), f]));
  const both = [...ka.keys()].filter((k) => kb.has(k));
  return {
    sameEvidence: a.evidence != null && a.evidence === b.evidence,
    evidence: evidenceMatch(a, b),
    modelStepsDelta: b.modelSteps - a.modelSteps,
    blockedDelta: b.blocked - a.blocked,
    sameRisk: a.risk === b.risk,
    sameVerdict: a.verdict === b.verdict,
    sameConfig: configLabel(a) === configLabel(b),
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
  const mine = (findings || []).filter((f) => f.investigationId === (run.findingsRunId || run.id));
  const sources = new Set(mine.flatMap((f) => (f.sources || []).map((s) => s.sourceId)));
  return { run, risk: run.risk, verdict: run.verdict, durationMs: run.durationMs, evidence: run.evidence, findings: mine.length,
    sources: sources.size, steps: run.steps, guard: run.guard, rounds: run.rounds };
}

// ---------------------------------------------------------------------------------------------- Experimento 01: equipo vs una IA sola
/**
 * Estado del lado del equipo: 'none' (sin ejecutar), 'running', 'completed', 'partial' o 'error', con las metricas de su ultima
 * ejecucion terminada. `runs` incluye las que siguen en curso; `findings` es report.findings.
 */
export function teamState(runs, findings, caseStatus) {
  const all = (runs || []).slice().sort((a, b) => new Date(a.startedAt) - new Date(b.startedAt));
  if (caseStatus === 'INVESTIGATING' || all.some((r) => r.status === 'RUNNING')) return { state: 'running', run: null };
  const run = all.length ? all[all.length - 1] : null;
  if (!run) return { state: 'none', run: null };
  const mine = (findings || []).filter((f) => f.investigationId === (run.findingsRunId || run.id));
  const sources = new Set(mine.flatMap((f) => (f.sources || []).map((s) => s.sourceId)));
  const state = run.status === 'FAILED' ? 'error' : run.status === 'PARTIAL' ? 'partial' : 'completed';
  return { state, run, risk: run.risk, verdict: run.verdict, durationMs: run.durationMs, evidence: run.evidence, findings: mine.length,
    sources: sources.size, steps: run.steps, rounds: run.rounds, assessment: run.assessment, limitations: run.limitations, errors: run.errors, config: run.config, auditor: run.auditor };
}

const SOURCE_LABEL = { ADVISORY_FEED: 'Boletín de alertas', OFFICIAL_REGISTRY: 'Registro oficial', LEXICAL_ANALYSIS: 'Análisis léxico', LOCAL_HEURISTICS: 'Reglas locales' };
const SOURCE_PRIORITY = ['ADVISORY_FEED', 'OFFICIAL_REGISTRY', 'LEXICAL_ANALYSIS'];
const STATUS_RANK = { REFUTED: 0, SUSPICIOUS: 1, CONFIRMED: 2 };
const CHECKABLE = new Set(['URL', 'OFFICIAL_ASSERTION', 'SENDER', 'ORGANIZATION']);

/**
 * Lo que el equipo comprobó con fuentes, separado de lo que no pudo verificar. Solo datos registrados en los hallazgos de la ejecucion:
 * `checked` (estado distinto de UNVERIFIABLE, con la fuente que mas pesa y la explicacion del hallazgo), `unverified` (sujetos sin fuente que los
 * cubra) y `signals` (patrones del texto evaluados por reglas locales, que no son una verificacion externa). Ordenado: refutado, sospechoso, confirmado.
 */
export function verifiedFacts(findings, run) {
  const out = { checked: [], unverified: [], signals: 0 };
  if (!run) return out;
  const mine = (findings || []).filter((f) => f.investigationId === (run.findingsRunId || run.id));
  const seen = new Set();
  for (const f of mine) {
    if (!CHECKABLE.has(f.claimType)) { out.signals += 1; continue; }
    const k = `${f.claimType}|${(f.subject || '').toLowerCase()}|${f.status}`;
    if (seen.has(k)) continue;
    seen.add(k);
    if (f.status === 'UNVERIFIABLE') { out.unverified.push({ subject: f.subject || '—', text: f.explanation || '' }); continue; }
    const srcs = f.sources || [];
    const best = SOURCE_PRIORITY.map((id) => srcs.find((s) => s.sourceId === id)).find(Boolean) || srcs[0] || null;
    out.checked.push({ subject: f.subject || '—', status: f.status, risk: f.risk, claimType: f.claimType, text: f.explanation || '',
      source: best ? (SOURCE_LABEL[best.sourceId] || best.sourceId) : null, sourceDetail: best && best.detail ? best.detail : null });
  }
  out.checked.sort((a, b) => (STATUS_RANK[a.status] ?? 9) - (STATUS_RANK[b.status] ?? 9));
  return out;
}

/** Estado del lado de Gemma sola. 'insufficient' = no hay evidencia; 'blocked' = hay una investigacion en curso (falsearia los tiempos). */
export function soloState({ busy, solo, error, hasEvidence, caseRunning }) {
  if (busy) return 'running';
  if (solo) return 'completed';
  if (error) return 'error';
  if (!hasEvidence) return 'insufficient';
  if (caseRunning) return 'blocked';
  return 'none';
}

/**
 * Diferencias entre los dos enfoques, sin declarar ganador. Solo hay filas con datos reales de ambos lados; lo que Gemma sola no
 * produce por diseno (fuentes, herramientas, auditoria) se informa como 0 / no disponible, no como un resultado calculado.
 */
export function compareApproaches(team, solo) {
  if (!team || !solo || !(team.state === 'completed' || team.state === 'partial')) return null;
  const fasterKnown = team.durationMs != null && solo.durationMs != null && team.durationMs !== solo.durationMs;
  const sameInput = !team.evidence || !solo.evidenceName ? 'unknown' : team.evidence === solo.evidenceName ? 'same' : 'different';
  return {
    sameInput,
    riskMatch: team.risk === solo.risk,
    faster: fasterKnown ? (team.durationMs < solo.durationMs ? 'team' : 'solo') : null,
    rows: [
      { key: 'risk', team: team.risk, solo: solo.risk, differs: team.risk !== solo.risk },
      { key: 'duration', team: team.durationMs, solo: solo.durationMs, differs: fasterKnown },
      { key: 'sources', team: team.sources, solo: 0, differs: team.sources !== 0 },
      { key: 'tools', team: team.steps, solo: 0, differs: team.steps !== 0 },
      { key: 'findings', team: team.findings, solo: null, differs: true },
      { key: 'audit', team: team.verdict, solo: null, differs: true },
    ],
  };
}
