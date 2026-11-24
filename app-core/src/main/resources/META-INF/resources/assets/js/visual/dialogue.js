// Dialogo entre agentes: convierte los eventos REALES de la ultima ejecucion en frases cortas en primera persona.
// Es una plantilla determinista (no usa Gemma): cada frase sale del tipo de evento, el agente y los datos que el evento
// ya trae (cantidades, estados, tarea delegada, contradiccion). Si un dato falta, la frase se vuelve generica; nunca se inventa.
import { latestRunEvents, roundOf } from './model.js';

const STATUS_WORD = { CONFIRMED: ['confirmada', 'confirmadas'], SUSPICIOUS: ['sospechosa', 'sospechosas'], REFUTED: ['refutada', 'refutadas'], UNVERIFIABLE: ['sin evidencia suficiente', 'sin evidencia suficiente'] };
const RISK_WORD = { HIGH: 'alto', MEDIUM: 'medio', LOW: 'bajo' };
const IMPERATIVE = { verificar: 'verifica', auditar: 'audita', extraer: 'extrae', analizar: 'analiza', investigar: 'investiga' };
const plural = (n, one, many) => `${n} ${n === 1 ? one : many}`;

function task(message) {
  const t = (message || '').replace(/^Delegacion A2A a [\w-]+: /, '').replace(/\s*\(ronda \d+\)/, '').trim();
  const [first, ...rest] = t.split(' ');
  return [IMPERATIVE[first] || first, ...rest].join(' ');
}

/**
 * @returns lineas {key, who, text, tone, stage, round}; `who` = id de agente | 'coordinator' | 'system'.
 * `stage` indica en que etapa de la demostracion se cuenta (2 Lumen, 3 Nexo, 4 Argos y nuevas rondas, 5 cierre).
 */
export function buildDialogue(events, upTo = Infinity) {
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
        say(e, 'coordinator', 'Abro la investigación.', 'info', 2);
        break;
      case 'A2A_DELEGATION':
        if (e.agent === 'auditor-agent') auditSeen = true;
        if (e.agent === 'visual-agent') say(e, 'coordinator', 'Lumen, lee la evidencia.', 'info', 2);
        else if (e.agent === 'investigator-agent') {
          const again = r > 1;
          say(e, 'coordinator', again ? `Se abre la ronda ${r}. Nexo, ${task(e.message)}.` : `Nexo, ${task(e.message)}.`, again ? 'warn' : 'info');
        } else if (e.agent === 'auditor-agent') say(e, 'coordinator', r > 1 ? `Argos, ${task(e.message)} de nuevo.` : `Argos, ${task(e.message)}.`);
        break;
      case 'TASK_UPDATE': {
        const s = p.state;
        if (s === 'WORKING' && e.agent === 'investigator-agent') say(e, e.agent, r > 1 ? 'Recibido. Verifico de nuevo.' : 'Recibido. Empiezo a verificar.');
        else if (s === 'WORKING' && e.agent === 'auditor-agent') say(e, e.agent, 'Recibido. Empiezo la auditoría.');
        else if (s === 'COMPLETED' && e.agent === 'investigator-agent') {
          say(e, e.agent, 'Terminé mi tarea.', 'ok');
          summaries.push({ line: lines[lines.length - 1], round: r });   // el resumen se completa con los hallazgos recibidos (pueden llegar despues del cierre de la tarea)
        } else if (s === 'FAILED') say(e, e.agent, 'No pude completar mi tarea.', 'bad');
        break;
      }
      case 'PARTIAL_RESULT':
        if (e.agent === 'visual-agent') {
          const n = p.claims || 0;
          const urls = (p.urls || []).length;
          say(e, e.agent, n ? `Extraje ${plural(n, 'afirmación', 'afirmaciones')}${urls ? ` y ${plural(urls, 'enlace', 'enlaces')}` : ''}.` : 'Terminé la extracción.', 'ok');
        }
        break;
      case 'TOOL_CALL':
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
        say(e, 'auditor-agent', `Hay una contradicción: ${(e.message || '').replace(/^Contradiccion detectada: /i, '')}`, 'warn');
        break;
      case 'AUDIT_COMPLETED':
        if (p.verdict === 'NEEDS_MORE_EVIDENCE') say(e, 'auditor-agent', 'Falta evidencia. No puedo aprobar todavía.', 'warn');
        else if (p.verdict === 'ACCEPTED') say(e, 'auditor-agent', `Auditoría aprobada.${RISK_WORD[p.risk] ? ` Riesgo ${RISK_WORD[p.risk]}.` : ''}`, 'ok');
        else if (p.verdict) say(e, 'auditor-agent', `Veredicto de la auditoría: ${p.verdict}.`, 'info');
        break;
      case 'REINVESTIGATION_REQUESTED': {
        const n = p.requests ? p.requests.length : 0;
        say(e, 'auditor-agent', n ? `Solicito verificar ${plural(n, 'afirmación adicional', 'afirmaciones adicionales')}.` : 'Solicito una nueva verificación.', 'warn');
        break;
      }
      case 'ERROR':
        say(e, 'system', e.message || 'Ocurrió un error.', 'bad');
        break;
      case 'INVESTIGATION_COMPLETED':
        say(e, 'coordinator', 'Investigación completada.', p.status === 'FAILED' ? 'bad' : 'ok', 5);
        break;
      default:
        break;
    }
  }
  for (const { line, round } of summaries) {
    const c = byRound.get(round) || {};
    const parts = Object.keys(STATUS_WORD).filter((k) => c[k]).map((k) => `${c[k]} ${STATUS_WORD[k][c[k] === 1 ? 0 : 1]}`);
    if (parts.length) line.text = `Terminé: ${parts.join(', ')}.`;
  }
  return lines;
}
