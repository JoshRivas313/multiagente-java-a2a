// Mensajes narrativos: traducen el estado derivado de eventos reales a frases cortas. Funciones puras y deterministas:
// no usan Gemma ni inventan datos; solo combinan agente, estado y los datos que el evento ya trae.
import { characterState } from './agents.js';
import { shortName } from './prefs.js';

const TOOL_TEXT = {
  inspect_domain: 'verificando el dominio', check_registry: 'consultando el registro oficial',
  query_advisory: 'consultando alertas de seguridad', check_contradictions: 'buscando contradicciones',
};
const plural = (n, one, many) => `${n} ${n === 1 ? one : many}`;

/** Frase breve sobre lo que hace (o hizo) un agente. */
export function agentLine(vs, id) {
  const a = vs.agents[id];
  const who = shortName(id);
  const st = characterState(vs, id);
  const again = a.round > 1;
  if (st === 'error') return `${who} no pudo completar su tarea`;
  if (id === 'visual-agent') {
    if (st === 'receiving') return a.transport === 'LOCAL' ? `${who} empezó a leer la evidencia` : `${who} recibió una tarea A2A`;
    if (st === 'working') return `${who} está analizando la evidencia`;
    if (st === 'done') {
      const x = vs.extraction;
      return x.done && x.claims ? `${who} completó la extracción: ${plural(x.claims, 'afirmación', 'afirmaciones')}${x.urls.length ? `, ${plural(x.urls.length, 'enlace', 'enlaces')}` : ''}` : `${who} completó la extracción`;
    }
    return 'Espera una evidencia';
  }
  if (id === 'investigator-agent') {
    if (st === 'receiving') return a.transport === 'LOCAL' ? (again ? `${who} verifica de nuevo (ronda ${a.round})` : `${who} empezó a investigar`) : (again ? `${who} recibió una nueva tarea A2A (ronda ${a.round})` : `${who} recibió una tarea A2A`);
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

/** Etiqueta corta del tipo de comunicacion A2A (la frase completa va en la conversacion). */
export function edgeLabel(edge) {
  if (!edge) return '';
  if (edge.transport === 'LOCAL') return edge.kind === 'reply' ? 'Resultado' : 'Llamada interna';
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
  if (st === 'working') items.push({ tone: 'info', title: 'Auditoría en curso', text: `${shortName('auditor-agent')} evalúa los hallazgos` });
  else if (st === 'review') {
    const q = vs.requests.find((x) => x.round === vs.agents['auditor-agent'].round);
    items.push({ tone: 'warn', title: 'Falta evidencia', text: q && q.count ? `${shortName('auditor-agent')} pidió verificar ${plural(q.count, 'afirmación', 'afirmaciones')}` : `${shortName('auditor-agent')} pidió una nueva verificación` });
  } else if (st === 'done') {
    const r = vs.rounds.get(vs.agents['auditor-agent'].round);
    items.push({ tone: 'ok', title: 'Auditoría completada', text: r && r.verdict === 'ACCEPTED' ? `${shortName('auditor-agent')} aprobó la evaluación de los hallazgos` : `${shortName('auditor-agent')} finalizó la evaluación de los hallazgos` });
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
