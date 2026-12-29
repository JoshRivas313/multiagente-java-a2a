// Dialogo entre agentes: convierte los eventos REALES de la ultima ejecucion en frases cortas en primera persona.
// Es una plantilla determinista (no usa Gemma): cada frase sale del tipo de evento, el agente y los datos que el evento
// ya trae (cantidades, estados, tarea delegada, contradiccion). Si un dato falta, la frase se vuelve generica; nunca se inventa.
import { latestRunEvents, roundOf } from './model.js';
import { VOICE, pick, plural as plural2 } from './voice.js';
import { allPrefs, shortName } from './prefs.js';

const STATUS_WORD = { CONFIRMED: ['confirmada', 'confirmadas'], SUSPICIOUS: ['sospechosa', 'sospechosas'], REFUTED: ['refutada', 'refutadas'], UNVERIFIABLE: ['sin evidencia suficiente', 'sin evidencia suficiente'] };
const RISK_WORD = { HIGH: 'alto', MEDIUM: 'medio', LOW: 'bajo' };
const IMPERATIVE = { verificar: 'verifica', auditar: 'audita', extraer: 'extrae', analizar: 'analiza', investigar: 'investiga' };
const plural = plural2;

function task(message) {
  const t = (message || '').replace(/^(Delegacion A2A|Llamada interna) a [\w-]+: /, '').replace(/\s*\(ronda \d+\)/, '').trim();
  const [first, ...rest] = t.split(' ');
  return [IMPERATIVE[first] || first, ...rest].join(' ');
}

/**
 * @returns lineas {key, who, text, tone, stage, round}; `who` = id de agente | 'coordinator' | 'system'.
 * `stage` indica en que etapa de la demostracion se cuenta (2 Lumen, 3 Nexo, 4 Argos y nuevas rondas, 5 cierre).
 */
export function buildDialogue(events, upTo = Infinity, prefs = null) {
  const P = prefs || allPrefs();                 // preferencias de presentacion por agente (nombre, estilo, detalle, tono)
  const nm = (id) => shortName(id, P);
  const o = (id) => ({ ...P[id], nm });          // opciones de redaccion del agente que habla
  const oc = { style: 'cercano', detail: 'breve', tone: 'voz', nm };   // el coordinador no tiene preferencias: solo usa los nombres visibles
  const steps = new Map();                       // ronda -> pasos Java reales del investigador
  const run = latestRunEvents(events).filter((e) => (e.id ?? 0) <= upTo);
  const lines = [];
  const byRound = new Map();      // ronda -> { STATUS: n } con los FINDING ya recibidos
  let auditSeen = false;
  const summaries = [];
  const say = (e, who, text, tone = 'info', stage = null, suffix = '') => {
    const st = stage ?? (auditSeen ? 4 : who === 'visual-agent' ? 2 : 3);
    const line = { key: `${e.id}:${who}${suffix}`, who, text, tone, stage: st, round: roundOf(e), at: e.at || null };
    lines.push(line);
    return line;
  };

  for (const e of run) {
    const r = roundOf(e);
    const p = e.payload || {};
    switch (e.type) {
      case 'INVESTIGATION_STARTED':
        say(e, 'coordinator', pick(VOICE.coordinator.start(), e.id), 'info', 2);
        break;
      case 'A2A_DELEGATION':
      case 'LOCAL_CALL':
        if (e.agent === 'auditor-agent') auditSeen = true;
        if (e.agent === 'visual-agent') say(e, 'coordinator', pick(VOICE.coordinator.toLumen(oc), e.id), 'info', 2);
        else if (e.agent === 'investigator-agent') {
          const again = r > 1;
          say(e, 'coordinator', pick(again ? VOICE.coordinator.toNexoAgain(oc, r, task(e.message)) : VOICE.coordinator.toNexo(oc, task(e.message)), e.id), again ? 'warn' : 'info');
        } else if (e.agent === 'auditor-agent') say(e, 'coordinator', pick(r > 1 ? VOICE.coordinator.toArgosAgain(oc, task(e.message)) : VOICE.coordinator.toArgos(oc, task(e.message)), e.id));
        break;
      case 'TASK_UPDATE': {
        const s = p.state;
        if (s === 'WORKING' && e.agent === 'investigator-agent') say(e, e.agent, pick(VOICE.nexo.ack(o('investigator-agent'), r > 1), e.id));
        else if (s === 'WORKING' && e.agent === 'auditor-agent') say(e, e.agent, pick(VOICE.argos.ack(o('auditor-agent')), e.id));
        else if (s === 'COMPLETED' && e.agent === 'investigator-agent') {
          say(e, e.agent, pick(VOICE.nexo.done(o('investigator-agent'), '', 0), e.id), 'ok');
          summaries.push({ line: lines[lines.length - 1], round: r, seed: e.id });   // el resumen se completa con los hallazgos recibidos (pueden llegar despues del cierre de la tarea)
        } else if (s === 'FAILED') say(e, e.agent, 'No pude completar mi tarea.', 'bad');
        break;
      }
      case 'PARTIAL_RESULT':
        if (e.agent === 'visual-agent') {
          const n = p.claims || 0;
          const urls = (p.urls || []).length;
          say(e, e.agent, pick(VOICE.lumen.done(o('visual-agent'), n, urls, p.model), e.id), 'ok');
        }
        break;
      case 'TOOL_CALL':
        if (e.agent === 'investigator-agent') steps.set(r, (steps.get(r) || 0) + 1);
        // Paso ReAct real (herramienta Java + observacion). Las repeticiones consecutivas de la misma accion se agrupan.
        if (p.tool) {
          const label = `${p.tool}${p.target ? `(${p.target})` : ''}`;
          const prev = lines[lines.length - 1];
          if (prev && prev.kind === 'tool' && prev.who === e.agent && prev.label === label && prev.round === r) {
            prev.count += 1; prev.text = p.observation || prev.text; prev.origin = p.origin; prev.durationMs += p.durationMs || 0; prev.at = e.at || prev.at;
          } else {
            const t = say(e, e.agent, p.observation || '', p.success === false ? 'warn' : 'info', null, ':tool');
            Object.assign(t, { kind: 'tool', label, count: 1, origin: p.origin, durationMs: p.durationMs || 0 });
          }
        }
        break;
      case 'FINDING':
        if (p.status) { const c = byRound.get(p.round ?? r) || {}; c[p.status] = (c[p.status] || 0) + 1; byRound.set(p.round ?? r, c); }
        break;
      case 'CONTRADICTION':
        say(e, 'auditor-agent', pick(VOICE.argos.contradiction(o('auditor-agent'), (e.message || '').replace(/^Contradicci[oó]n detectada: /i, '')), e.id), 'warn');
        break;
      case 'AUDIT_COMPLETED':
        if (p.verdict === 'NEEDS_MORE_EVIDENCE') say(e, 'auditor-agent', pick(VOICE.argos.needMore(o('auditor-agent')), e.id), 'warn');
        else if (p.verdict === 'ACCEPTED') say(e, 'auditor-agent', pick(VOICE.argos.approved(o('auditor-agent'), r, RISK_WORD[p.risk] ? ` Riesgo ${RISK_WORD[p.risk]}.` : ''), e.id), 'ok');
        else if (p.verdict) say(e, 'auditor-agent', `Veredicto de la auditoría: ${p.verdict}.`, 'info');
        break;
      case 'REINVESTIGATION_REQUESTED': {
        const n = p.requests ? p.requests.length : 0;
        say(e, 'auditor-agent', pick(VOICE.argos.request(o('auditor-agent'), n), e.id), 'warn');
        break;
      }
      case 'ERROR':
        say(e, 'system', e.message || 'Ocurrió un error.', 'bad');
        break;
      case 'INVESTIGATION_COMPLETED':
        say(e, 'coordinator', pick(VOICE.coordinator.done(), e.id), p.status === 'FAILED' ? 'bad' : 'ok', 5);
        break;
      default:
        break;
    }
  }
  for (const { line, round, seed } of summaries) {
    const c = byRound.get(round) || {};
    const parts = Object.keys(STATUS_WORD).filter((k) => c[k]).map((k) => `${c[k]} ${STATUS_WORD[k][c[k] === 1 ? 0 : 1]}`);
    line.text = pick(VOICE.nexo.done(o('investigator-agent'), parts.join(', '), steps.get(round) || 0), seed);
  }
  return lines;
}
