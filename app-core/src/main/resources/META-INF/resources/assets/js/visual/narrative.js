// Mensajes narrativos: traducen el estado derivado de eventos reales a frases cortas. Funciones puras y deterministas:
// no usan Gemma ni inventan datos; solo combinan agente, estado y los datos que el evento ya trae.
import { IDENTITY, characterState } from './agents.js';

const TOOL_TEXT = {
  inspect_domain: 'verificando el dominio', check_registry: 'consultando el registro oficial',
  query_advisory: 'consultando alertas de seguridad', check_contradictions: 'buscando contradicciones',
};
const plural = (n, one, many) => `${n} ${n === 1 ? one : many}`;

/** Frase breve sobre lo que hace (o hizo) un agente. */
export function agentLine(vs, id) {
  const a = vs.agents[id];
  const who = IDENTITY[id].short;
  const st = characterState(vs, id);
  const again = a.round > 1;
  if (st === 'error') return `${who} no pudo completar su tarea`;
  if (id === 'visual-agent') {
    if (st === 'receiving') return `${who} recibió una tarea A2A`;
    if (st === 'working') return `${who} está analizando la evidencia`;
    if (st === 'done') {
      const x = vs.extraction;
      return x.done && x.claims ? `${who} completó la extracción: ${plural(x.claims, 'afirmación', 'afirmaciones')}${x.urls.length ? `, ${plural(x.urls.length, 'enlace', 'enlaces')}` : ''}` : `${who} completó la extracción`;
    }
    return 'Espera una evidencia';
  }
  if (id === 'investigator-agent') {
    if (st === 'receiving') return again ? `${who} recibió una nueva tarea A2A (ronda ${a.round})` : `${who} recibió una tarea A2A`;
    if (st === 'working') {
      const t = a.lastAction && TOOL_TEXT[a.lastAction.tool];
      return a.lastAction ? (t ? `${who} está ${t}` : `${who} está consultando herramientas Java`) : (again ? `${who} verifica de nuevo (ronda ${a.round})` : `${who} está investigando`);
    }
    if (st === 'done') return `${who} completó la investigación`;
    return 'Espera hallazgos que verificar';
  }
  if (st === 'receiving') return `${who} recibió una tarea A2A`;
  if (st === 'working') return again ? `${who} evalúa de nuevo los resultados` : `${who} está auditando los resultados`;
  if (st === 'review') {
    const q = vs.requests.find((x) => x.round === a.round);
    return q && q.count ? `${who} necesita verificar ${plural(q.count, 'afirmación adicional', 'afirmaciones adicionales')}` : `${who} necesita más evidencia`;
  }
  if (st === 'done') return `${who} completó la auditoría`;
  return 'Espera los hallazgos del investigador';
}

/**
 * Texto breve de una comunicacion A2A (arista) con lo que el evento ya trae. La ruta real pasa por el coordinador:
 * 'delegate'/'rework' (coordinador -> agente), 'reply' (agente -> coordinador) y 'request' (Argos -> coordinador).
 */
export function edgeText(vs, edge) {
  if (!edge) return '';
  const agent = edge.from === 'coordinator' ? edge.to : edge.from;
  const who = IDENTITY[agent] ? IDENTITY[agent].short : 'el agente';
  if (edge.kind === 'request') {
    const q = vs.requests.find((x) => x.round === edge.round);
    return q && q.count ? `${who} solicita verificar ${plural(q.count, 'afirmación', 'afirmaciones')}` : `${who} solicitó una nueva verificación`;
  }
  if (edge.kind === 'delegate' || edge.kind === 'rework') {
    const what = agent === 'visual-agent' ? 'la extracción' : agent === 'investigator-agent' ? (edge.kind === 'rework' ? 'una nueva investigación' : 'una investigación') : agent === 'auditor-agent' ? (edge.round > 1 ? 'una nueva auditoría' : 'una auditoría') : 'una tarea';
    return `El coordinador asignó ${what} a ${who}`;
  }
  if (edge.kind === 'reply') {
    if (agent === 'visual-agent') return vs.extraction.done && vs.extraction.claims ? `${who} extrajo ${plural(vs.extraction.claims, 'afirmación', 'afirmaciones')}` : `${who} devolvió su resultado`;
    if (agent === 'investigator-agent') return `${who} devolvió sus hallazgos`;
    const r = vs.rounds.get(edge.round);
    return r && r.requestedMore ? `${who} pidió más evidencia` : `${who} devolvió su evaluación`;
  }
  return 'Tarea A2A';
}

/** Motivo de una nueva ronda, con los datos del evento REINVESTIGATION_REQUESTED (la contradiccion se muestra aparte). */
export function requestReason(vs, round) {
  const q = vs.requests.find((x) => x.round === round);
  if (!q) return null;
  return q.count ? `Argos pidió verificar ${plural(q.count, 'afirmación', 'afirmaciones')} con evidencia insuficiente` : 'Argos necesita más evidencia';
}

/** Fase del ciclo de auditoria de la ultima ronda: none | inv | rework | aud | request | done. */
export function auditPhase(vs) {
  const rounds = [...vs.rounds.values()].sort((a, b) => a.n - b.n);
  if (!rounds.length) return { phase: 'none', round: 0 };
  const r = rounds[rounds.length - 1];
  let phase = 'idle';
  if (vs.finished) phase = 'done';
  else if (r.auditor === 'working') phase = 'aud';
  else if (r.investigator === 'working') phase = r.n > 1 ? 'rework' : 'inv';
  else if (r.requestedMore && r.auditor === 'done') phase = 'request';
  else if (r.auditor === 'done') phase = 'done';
  return { phase, round: r.n };
}

/** Mensaje principal de la escena: el del agente activo o, si no hay, el cierre de la ultima fase. */
export function narration(vs) {
  if (!vs.started) return { id: null, tone: 'idle', text: 'Esperando una investigación' };
  if (vs.finished) return { id: 'auditor-agent', tone: vs.failed ? 'bad' : 'ok', text: vs.failed ? 'La investigación terminó con errores' : 'La investigación terminó' };
  const { phase, round } = auditPhase(vs);
  if (phase === 'request') return { id: 'auditor-agent', tone: 'warn', text: agentLine(vs, 'auditor-agent') };
  if (phase === 'rework') return { id: 'investigator-agent', tone: 'warn', text: `Se inició una nueva ronda de investigación (ronda ${round})` };
  const act = vs.activeAgent;
  if (act) return { id: act, tone: characterState(vs, act) === 'error' ? 'bad' : 'info', text: agentLine(vs, act) };
  const failed = Object.keys(vs.agents).find((id) => characterState(vs, id) === 'error');
  if (failed) return { id: failed, tone: 'bad', text: agentLine(vs, failed) };
  const last = vs.edges[vs.edges.length - 1];
  const id = last ? (last.from === 'coordinator' ? last.to : last.from) : 'visual-agent';
  return { id, tone: 'info', text: agentLine(vs, id) };
}

/** Etiqueta corta del tipo de comunicacion A2A (la frase completa va en la conversacion). */
export function edgeLabel(edge) {
  if (!edge) return '';
  return edge.kind === 'request' ? 'Solicitud A2A' : edge.kind === 'reply' ? 'Resultado A2A' : 'Delegación A2A';
}

/** Resultado resumido de un agente para su tarjeta; vacio si todavia no hay nada que resumir. */
export function resultLine(vs, id) {
  const st = characterState(vs, id);
  if (st === 'error') return 'No completó la tarea';
  if (st !== 'done' && st !== 'review') return '';
  if (id === 'visual-agent') {
    const x = vs.extraction;
    return x.done && x.claims ? `Extrajo ${plural(x.claims, 'afirmación', 'afirmaciones')}` : 'Completó la extracción';
  }
  if (id === 'investigator-agent') {
    const n = vs.findings.size;
    return n ? `Verificó ${plural(n, 'afirmación', 'afirmaciones')}` : 'Completó la investigación';
  }
  if (st === 'review') return 'Pidió más evidencia';
  const r = vs.rounds.get(vs.agents[id].round);
  return r && r.verdict === 'ACCEPTED' ? 'Aprobó la auditoría' : 'Auditó los hallazgos';
}

/** Hallazgos clave: solo cifras que ya llegaron por eventos; lo que no existe no se muestra. */
export function keyFindings(vs) {
  const c = {};
  for (const f of vs.findings.values()) c[f.status] = (c[f.status] || 0) + 1;
  const items = [];
  const k = vs.contradictions[0];
  if (k) items.push({ tone: 'bad', title: 'Contradicción', text: k.message + (vs.contradictions.length > 1 ? ` (+${vs.contradictions.length - 1} más)` : '') });
  if (c.SUSPICIOUS) items.push({ tone: 'warn', title: plural(c.SUSPICIOUS, 'sospechosa', 'sospechosas'), text: 'Afirmaciones marcadas como sospechosas' });
  if (c.REFUTED) items.push({ tone: 'bad', title: plural(c.REFUTED, 'refutada', 'refutadas'), text: 'Contradichas por una fuente verificable' });
  if (c.UNVERIFIABLE) items.push({ tone: 'info', title: `${c.UNVERIFIABLE} sin evidencia suficiente`, text: 'No hay evidencia concluyente' });
  const st = characterState(vs, 'auditor-agent');
  if (st === 'working') items.push({ tone: 'info', title: 'Auditoría en curso', text: 'Argos evalúa los hallazgos' });
  else if (st === 'review') {
    const q = vs.requests.find((x) => x.round === vs.agents['auditor-agent'].round);
    items.push({ tone: 'warn', title: 'Falta evidencia', text: q && q.count ? `Argos pidió verificar ${plural(q.count, 'afirmación', 'afirmaciones')}` : 'Argos pidió una nueva verificación' });
  } else if (st === 'done') {
    const r = vs.rounds.get(vs.agents['auditor-agent'].round);
    items.push({ tone: 'ok', title: 'Auditoría completada', text: r && r.verdict === 'ACCEPTED' ? 'Argos aprobó la evaluación de los hallazgos' : 'Argos finalizó la evaluación de los hallazgos' });
  }
  return items;
}

const RISK_ORDER = { LOW: 1, MEDIUM: 2, HIGH: 3 };

/** Hallazgos recibidos hasta ahora (orden de llegada). `history` (reporte) aporta las fuentes de esa version exacta del hallazgo. */
export function liveFindings(vs, history = []) {
  const byId = new Map(history.map((h) => [h.id, h]));
  return [...vs.findings.values()].map((f) => {
    const h = byId.get(f.findingId);
    return { claimId: f.claimId, findingId: f.findingId, status: f.status, risk: f.risk, round: f.round, title: f.subject || (h && h.claim) || f.claimId,
      sources: h ? [...new Set((h.sources || []).map((x) => x.name.split(' (')[0]))] : [] };
  });
}

/** Riesgo mas alto detectado hasta el momento (parcial; el riesgo global solo se conoce al terminar). */
export function highestRisk(vs) {
  let best = null;
  for (const f of vs.findings.values()) if (RISK_ORDER[f.risk] && (!best || RISK_ORDER[f.risk] > RISK_ORDER[best])) best = f.risk;
  return best;
}
