// HUD del caso: resume en pocos numeros lo que ya ocurrio, solo a partir de eventos reales (TOOL_CALL, FINDING, AUDIT_COMPLETED...).
// No inventa nada: sin eventos devuelve ceros y riesgo UNKNOWN. Funcion pura para poder probarla con node --test.
import { latestRunEvents, roundOf } from './model.js';

const RISK_RANK = { UNKNOWN: 0, LOW: 1, MEDIUM: 2, HIGH: 3 };
const TOOL_LABEL = {
  inspect_domain: 'Inspeccionar dominio',
  check_registry: 'Registro oficial',
  query_advisory: 'Boletín de alertas',
  check_contradictions: 'Contradicciones',
  check_source_coverage: 'Cobertura de fuentes',
  request_verification: 'Pedir verificación',
};

export function toolLabel(tool) { return TOOL_LABEL[tool] || tool; }

/**
 * @param events todos los eventos conocidos
 * @param upTo   id de evento hasta el cual se calcula (repeticion de animacion); omitido = todos
 */
export function deriveHud(events, upTo = Infinity) {
  const run = latestRunEvents(events).filter((e) => (e.id ?? 0) <= upTo);
  const h = {
    steps: 0, model: 0, guard: 0, rejected: 0, executed: 0, findings: 0, contradictions: 0,
    rounds: 0, risk: 'UNKNOWN', last: null, started: false, finished: false, status: null, verdict: null, startedAt: null, endedAt: null,
  };
  const findings = new Map();
  for (const e of run) {
    const r = roundOf(e);
    if (r != null && r > h.rounds) h.rounds = r;
    switch (e.type) {
      case 'INVESTIGATION_STARTED': h.started = true; h.startedAt = e.at || null; break;
      case 'TOOL_CALL': {
        const p = e.payload;
        if (!p) break;
        h.steps += 1;
        if (p.origin === 'GUARD') h.guard += 1; else h.model += 1;
        if (p.success === false) h.rejected += 1; else h.executed += 1;
        h.last = { agent: e.agent, tool: p.tool, origin: p.origin, success: p.success !== false };
        break;
      }
      case 'FINDING': if (e.payload && e.payload.claimId) findings.set(e.payload.claimId, e.payload); break;
      case 'CONTRADICTION': h.contradictions += 1; break;
      case 'INVESTIGATION_COMPLETED':
        h.finished = true; h.endedAt = e.at || null;
        h.status = e.payload && e.payload.status; h.verdict = e.payload && e.payload.verdict;
        if (e.payload && e.payload.risk) h.risk = e.payload.risk;
        break;
      default: break;
    }
  }
  h.findings = findings.size;
  if (!h.finished) {
    for (const f of findings.values()) if ((RISK_RANK[f.risk] || 0) > (RISK_RANK[h.risk] || 0)) h.risk = f.risk;
  }
  return h;
}

/** Duracion en segundos entre inicio y fin, o null si falta alguno (no se estima). */
export function durationSeconds(h) {
  if (!h.startedAt || !h.endedAt) return null;
  const s = (Date.parse(h.endedAt) - Date.parse(h.startedAt)) / 1000;
  return Number.isFinite(s) && s >= 0 ? Math.round(s) : null;
}

export function formatDuration(sec) {
  if (sec == null) return '—';
  return sec < 60 ? `${sec} s` : `${Math.floor(sec / 60)} min ${String(sec % 60).padStart(2, '0')} s`;
}

export const RISK_LABEL = { UNKNOWN: 'Sin dato', LOW: 'Bajo', MEDIUM: 'Medio', HIGH: 'Alto' };
export const RISK_FILL = { UNKNOWN: 0, LOW: 1, MEDIUM: 2, HIGH: 3 };
