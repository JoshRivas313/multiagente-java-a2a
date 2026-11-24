// Componentes compartidos entre las etapas y "Detalles tecnicos": una sola implementacion por pieza.
import { el, icon, agentBadge, fmtTime } from '../ui.js';
import { IDENTITY, character, displayName } from './agents.js';
import { shortName } from './prefs.js';
import { agentLine } from './narrative.js';
import { characterState as stateOf } from './agents.js';

export const EVENT_LABEL = {
  INVESTIGATION_STARTED: 'Inicio', TASK_CREATED: 'Tarea creada', AGENT_STARTED: 'Agente en marcha', A2A_DELEGATION: 'Delegación A2A',
  TOOL_CALL: 'Herramienta Java', TASK_UPDATE: 'Estado de la tarea', PARTIAL_RESULT: 'Resultado parcial', FINDING: 'Hallazgo',
  CONTRADICTION: 'Contradicción', REINVESTIGATION_REQUESTED: 'Nueva verificación solicitada', AUDIT_COMPLETED: 'Auditoría',
  ERROR: 'Error', INVESTIGATION_COMPLETED: 'Finalizado',
};
export const TASK_KIND = { EXTRACTION: 'Extracción', INVESTIGATION: 'Investigación', AUDIT: 'Auditoría' };
export const AGENT_INFO = {
  'visual-agent': { name: 'Agente visual', icon: 'eye', how: 'Extracción estructurada con Gemma multimodal en una sola llamada (sin ciclo ReAct); Java valida la salida.' },
  'investigator-agent': { name: 'Agente investigador', icon: 'search', how: 'Ciclo ReAct: Gemma elige la herramienta Java, Java la ejecuta y devuelve la observación.' },
  'auditor-agent': { name: 'Agente auditor', icon: 'shield', how: 'Ciclo ReAct sobre los hallazgos; Java decide el veredicto con sus reglas.' },
};
export const origin = (o) => (o === 'MODEL' ? 'Gemma decidió' : 'Java completó');

export function fmtMs(ms) {
  if (ms == null) return '—';
  if (ms < 1000) return `${ms} ms`;
  const s = ms / 1000;
  return s < 60 ? `${s.toFixed(1)} s` : `${Math.floor(s / 60)} min ${Math.round(s % 60)} s`;
}

const taskMs = (t) => new Date(t.updatedAt).getTime() - new Date(t.createdAt).getTime();
const stateChip = (s) => el('span', { class: `chip !py-0 ${s === 'COMPLETED' ? 'chip-ok' : s === 'FAILED' ? 'chip-bad' : 'chip-info'}`, text: s });

const stepRow = (c, detailed) => el('li', { class: 'flex items-start gap-2 rounded-lg bg-surface2 px-3 py-2 text-sm' },
  icon(c.success ? 'check' : 'alert', `mt-0.5 h-4 w-4 shrink-0 ${c.success ? 'text-ok' : 'text-warn'}`),
  el('span', { class: 'min-w-0 break-words' },
    el('span', { class: 'font-mono text-xs text-muted', text: `${c.n}. ` }),
    el('span', { class: 'font-mono font-semibold', text: `${c.tool}${c.target ? `(${c.target})` : ''}` }), ` → ${c.observation}`,
    c.objective && detailed ? el('span', { class: 'block text-xs text-muted', text: c.objective }) : null,
    el('span', { class: `ml-2 chip !py-0 ${c.origin === 'MODEL' ? 'chip-info' : 'chip-muted'}`, text: origin(c.origin) }),
    detailed ? el('span', { class: 'ml-1 font-mono text-xs text-muted', text: fmtMs(c.durationMs) }) : null));

/** Una accion repetida (misma herramienta y objetivo) se agrupa; al expandirla se ve cada ejecucion real con su origen. */
function groupRow(g, detailed) {
  const last = g[g.length - 1];
  const model = g.filter((c) => c.origin === 'MODEL').length;
  const guard = g.length - model;
  return el('li', {}, el('details', { class: 'rounded-lg bg-surface2 text-sm' },
    el('summary', { class: 'flex cursor-pointer flex-wrap items-center gap-2 px-3 py-2' },
      icon(last.success ? 'check' : 'alert', `h-4 w-4 shrink-0 ${last.success ? 'text-ok' : 'text-warn'}`),
      el('span', { class: 'font-mono font-semibold', text: `${last.tool}${last.target ? `(${last.target})` : ''}` }), el('span', { class: 'chip chip-muted !py-0', text: `×${g.length}` }),
      el('span', { class: 'min-w-0 break-words text-muted', text: `→ ${last.observation}` }),
      model ? el('span', { class: 'chip chip-info !py-0', text: `${origin('MODEL')} ×${model}` }) : null, guard ? el('span', { class: 'chip chip-muted !py-0', text: `${origin('GUARD')} ×${guard}` }) : null),
    el('ol', { class: 'space-y-1.5 px-2 pb-2' }, g.map((c) => stepRow(c, detailed)))));
}

/** Pasos ReAct agrupados por herramienta+objetivo. Mismo componente en la etapa 3 y en Detalles tecnicos; no se pierde ninguna observacion. */
export function reactSteps(calls, { detailed = false, waiting = '' } = {}) {
  if (!calls.length) return el('p', { class: 'text-sm text-muted', text: waiting || 'Sin herramientas registradas.' });
  const groups = new Map();
  calls.forEach((c) => { const k = `${c.tool}|${c.target || ''}`; if (!groups.has(k)) groups.set(k, []); groups.get(k).push(c); });
  return el('ol', { class: 'space-y-1.5' }, [...groups.values()].map((g) => (g.length === 1 ? stepRow(g[0], detailed) : groupRow(g, detailed))));
}

export function stepsSummary(calls) {
  const model = calls.filter((c) => c.origin === 'MODEL').length;
  const guard = calls.length - model;
  return `${calls.length} paso${calls.length === 1 ? '' : 's'} Java${model ? ` · ${model} decidido${model === 1 ? '' : 's'} por Gemma` : ''}${guard ? ` · ${guard} completado${guard === 1 ? '' : 's'} por Java` : ''}`;
}

/**
 * Panel de un agente. `compact` (etapa 3): tarea y un resumen; los pasos solo se ven si el usuario los expande.
 * `detailed` (Detalles tecnicos): pasos visibles con objetivo y duracion y tareas A2A reales.
 */
export function agentPanel(vs, id, { tasks = null, detailed = false, compact = false, open = false, onToggle = null } = {}) {
  const a = vs.agents[id];
  const idn = IDENTITY[id];
  const working = a.status === 'working' || a.status === 'delegated';
  const mine = tasks ? tasks.filter((t) => t.agent === id) : [];
  const last = mine[mine.length - 1];
  const result = a.status === 'failed' ? 'La tarea falló.' : a.status === 'done' ? (last && last.summary) || 'Tarea completada.' : working ? 'En curso: aún no hay conclusión.' : 'Todavía no recibió tareas.';
  const head = el('div', { class: 'flex flex-wrap items-center gap-2' }, el('p', { class: 'text-lg font-extrabold', text: displayName(id) }), el('span', { class: 'text-sm text-muted', text: idn.role }),
    a.round ? el('span', { class: 'chip chip-muted', text: `Ronda ${a.round}` }) : null, a.a2aState ? el('span', { class: 'chip chip-info', text: `A2A ${a.a2aState}` }) : null);
  const waiting = working ? 'Esperando la primera acción…' : 'Sin herramientas registradas en esta tarea.';
  let tools;
  if (id === 'visual-agent') tools = el('p', { class: 'text-sm text-muted', text: AGENT_INFO[id].how });
  else if (compact) {
    tools = a.calls.length
      ? el('details', { class: 'steps-details', open: open || null, ontoggle: (e) => onToggle && onToggle(e.currentTarget.open) },
        el('summary', { class: 'cursor-pointer text-sm font-semibold text-primary', text: `${stepsSummary(a.calls)} · ver detalle` }), el('div', { class: 'mt-2' }, reactSteps(a.calls)))
      : el('p', { class: 'text-sm text-muted', text: waiting });
  } else tools = el('div', {}, el('p', { class: 'kicker', text: 'Herramientas Java y observaciones' }), el('div', { class: 'mt-1' }, reactSteps(a.calls, { detailed, waiting })));
  return el('div', { class: compact ? 'space-y-2' : 'space-y-3' }, head, a.task ? el('p', { class: 'text-sm', text: a.task }) : null,
    last && last.a2aTaskId ? el('p', { class: 'font-mono text-xs text-muted', title: last.a2aTaskId, text: `Tarea A2A ${last.a2aTaskId.slice(0, 8)}…` }) : null, tools,
    !compact || a.status === 'failed' || (last && last.summary) ? el('p', { class: `text-sm ${a.status === 'failed' ? 'font-semibold text-bad' : 'text-muted'}`, role: a.status === 'failed' ? 'alert' : null, text: result }) : null,
    detailed && mine.length ? taskTable(mine) : null);
}

export function taskTable(tasks, { withAgent = false } = {}) {
  const heads = [...(withAgent ? ['Hora', 'Agente'] : []), 'Ronda', 'Tarea', 'Estado', 'Id A2A', 'Duración', ...(withAgent ? ['Resultado'] : [])];
  return el('div', { class: 'overflow-x-auto' }, el('table', { class: 'w-full min-w-[34rem] text-left text-xs' },
    el('caption', { class: 'sr-only', text: 'Tareas A2A' }),
    el('thead', { class: 'uppercase tracking-wide text-muted' }, el('tr', {}, heads.map((h) => el('th', { scope: 'col', class: 'py-1.5 pr-3 font-semibold', text: h })))),
    el('tbody', { class: 'divide-y divide-line align-top' }, tasks.map((t) => el('tr', {},
      withAgent ? el('td', { class: 'py-1.5 pr-3 font-mono', text: fmtTime(t.createdAt) }) : null,
      withAgent ? el('td', { class: 'py-1.5 pr-3' }, agentBadge(t.agent)) : null,
      el('td', { class: 'py-1.5 pr-3', text: t.round === 0 ? '—' : String(t.round) }),
      el('td', { class: 'py-1.5 pr-3', text: TASK_KIND[t.kind] || t.kind }),
      el('td', { class: 'py-1.5 pr-3' }, stateChip(t.state)),
      el('td', { class: 'py-1.5 pr-3 font-mono text-muted', title: t.contextId || '', text: t.a2aTaskId ? `${t.a2aTaskId.slice(0, 8)}…` : '—' }),
      el('td', { class: 'py-1.5 pr-3 font-mono', text: fmtMs(taskMs(t)) }),
      withAgent ? el('td', { class: 'py-1.5 text-muted', text: t.error || t.summary || '' }) : null)))));
}

/** Secuencia de mensajes A2A reconstruida desde eventos persistidos (delegaciones, respuestas y solicitudes del auditor). */
export function a2aMessages(events) {
  const lanes = ['coordinator', 'visual-agent', 'investigator-agent', 'auditor-agent'];
  const laneName = { coordinator: 'Coordinador', 'visual-agent': 'Visual', 'investigator-agent': 'Investigador', 'auditor-agent': 'Auditor' };
  const rows = [];
  for (const e of events) {
    if (e.type === 'A2A_DELEGATION') rows.push({ from: 'coordinator', to: e.agent, label: e.message.replace(/^Delegacion A2A a [\w-]+: /, ''), at: e.at });
    else if (e.type === 'TASK_UPDATE' && e.payload && (e.payload.state === 'COMPLETED' || e.payload.state === 'FAILED')) rows.push({ from: e.agent, to: 'coordinator', label: `Tarea ${e.payload.state}`, at: e.at, bad: e.payload.state === 'FAILED' });
    else if (e.type === 'REINVESTIGATION_REQUESTED') rows.push({ from: 'auditor-agent', to: 'coordinator', label: 'Solicita nueva verificación', at: e.at, warn: true });
  }
  if (!rows.length) return el('p', { class: 'text-sm text-muted', text: 'Aún no hay mensajes A2A.' });
  const grid = el('div', { class: 'min-w-[32rem] space-y-1.5', role: 'list', 'aria-label': 'Secuencia de mensajes A2A entre agentes' },
    el('div', { class: 'grid grid-cols-4 gap-1 text-center text-xs font-bold', 'aria-hidden': 'true' }, lanes.map((l) => el('span', { class: 'rounded-lg bg-surface2 py-1', text: laneName[l] }))));
  rows.slice(-20).forEach((m) => {
    const a = lanes.indexOf(m.from);
    const b = lanes.indexOf(m.to);
    const tone = m.bad ? 'text-bad' : m.warn ? 'text-warn' : 'text-primary';
    grid.append(el('div', { class: 'grid grid-cols-4 items-center gap-1', role: 'listitem', 'aria-label': `${fmtTime(m.at)}: ${laneName[m.from]} a ${laneName[m.to]}: ${m.label}` },
      el('div', { class: `flex items-center gap-1 text-xs ${tone}`, style: `grid-column: ${Math.min(a, b) + 1} / span ${Math.abs(a - b) + 1}` },
        b > a ? null : el('span', { 'aria-hidden': 'true', text: '◀' }), el('span', { class: 'h-px flex-1 bg-current', 'aria-hidden': 'true' }),
        el('span', { class: 'max-w-[60%] truncate px-1 text-center font-semibold', title: m.label, text: m.label }),
        el('span', { class: 'h-px flex-1 bg-current', 'aria-hidden': 'true' }), b > a ? el('span', { 'aria-hidden': 'true', text: '▶' }) : null)));
  });
  return el('div', { class: 'overflow-x-auto' }, grid);
}

export { IDENTITY };

const FIXED = { coordinator: 'COORDINADOR', system: 'SISTEMA' };
const WHO = (who) => (IDENTITY[who] ? displayName(who) : FIXED[who] || who);

function avatar(who, active) {
  if (IDENTITY[who]) return character(who, { state: active ? 'working' : 'idle', size: 44 });
  return el('span', { class: 'chat-avatar', 'aria-hidden': 'true' }, icon(who === 'system' ? 'alert' : 'radar', 'h-5 w-5'));
}

/**
 * Conversacion entre agentes (linea de tiempo). `lines` sale de dialogue.js (eventos reales). Si un agente de `typingFor` esta
 * trabajando ahora mismo, se muestra "escribiendo..." con su accion actual (derivada del estado real, no simulada).
 */
export function chatFeed(lines, vs, st, { typingFor = [] } = {}) {
  const feed = el('ol', { class: 'chat-feed', 'aria-label': 'Conversación entre agentes', tabindex: '0' });
  let lastRound = 0;
  lines.forEach((l) => {
    if (l.round > 1 && l.round > lastRound) {
      feed.append(el('li', { class: 'round-divider', role: 'separator' }, el('span', { text: `Ronda ${l.round}` })));
    }
    if (l.round) lastRound = Math.max(lastRound, l.round);
    const isNew = !st.revealed.has(`chat:${l.key}`);
    st.revealed.add(`chat:${l.key}`);
    if (l.kind === 'tool') {
      feed.append(el('li', { class: `chat-tool ${isNew ? 'reveal' : ''}`, 'data-agent': l.who, 'data-tone': l.tone },
        el('span', { class: 'chat-dot', 'aria-hidden': 'true' }),
        el('span', { class: 'tool-who', text: IDENTITY[l.who] ? shortName(l.who) : l.who }),
        el('span', { class: 'min-w-0 flex-1 break-words' }, el('span', { class: 'font-mono font-semibold', text: l.label }), ` → ${l.text}`),
        el('span', { class: 'chat-meta' }, l.count > 1 ? el('span', { class: 'chip chip-muted !py-0', text: `×${l.count}` }) : null,
          el('span', { class: `chip !py-0 ${l.origin === 'MODEL' ? 'chip-info' : 'chip-muted'}`, text: origin(l.origin) }),
          el('span', { class: 'font-mono text-xs text-muted', text: fmtMs(l.durationMs) }))));
      return;
    }
    feed.append(el('li', { class: `chat-line ${isNew ? 'reveal' : ''}`, 'data-who': l.who, 'data-agent': IDENTITY[l.who] ? l.who : null, 'data-tone': l.tone },
      el('span', { class: 'chat-dot', 'aria-hidden': 'true' }), avatar(l.who, false),
      el('div', { class: 'bubble' }, el('span', { class: 'bubble-who', text: WHO(l.who) }), el('p', { class: 'bubble-text', text: l.text })),
      el('div', { class: 'chat-meta' }, l.round > 1 ? el('span', { class: 'chip chip-info !py-0', text: `Ronda ${l.round}` }) : null,
        l.at ? el('time', { class: 'font-mono text-sm text-muted', datetime: l.at, text: fmtTime(l.at) }) : null)));
  });
  const typing = !vs.finished && vs.activeAgent && typingFor.includes(vs.activeAgent) ? vs.activeAgent : null;
  if (typing) {
    feed.append(el('li', { class: 'chat-line chat-typing', 'data-agent': typing, 'data-who': typing },
      el('span', { class: 'chat-dot', 'aria-hidden': 'true' }), avatar(typing, true),
      el('div', { class: 'bubble' }, el('span', { class: 'bubble-who', text: WHO(typing) }),
        el('p', { class: 'bubble-text' }, el('span', { class: 'typing-dots', 'aria-hidden': 'true' }, el('i'), el('i'), el('i')), ` ${agentLine(vs, typing)}`))));
  }
  if (!lines.length && !typing) feed.append(el('li', { class: 'p-2 text-sm text-muted', text: 'Todavía no hay mensajes entre los agentes.' }));
  return feed;
}

/** Hora corta de 24 h para linea de vida de las tareas. */
export function clock(at) {
  if (!at) return '';
  try { return new Date(at).toLocaleTimeString('es', { hour12: false }); } catch (e) { return ''; }
}

export function fmtElapsed(ms) {
  const s = Math.max(0, Math.round(ms / 1000));
  return s < 60 ? `${s} s` : `${Math.floor(s / 60)} min ${String(s % 60).padStart(2, '0')} s`;
}

const LIFE = { SUBMITTED: 'Enviada', WORKING: 'Trabajando', COMPLETED: 'Completada', FAILED: 'Falló', CANCELED: 'Cancelada', REJECTED: 'Rechazada' };
/** Ciclo de vida real de la ultima tarea A2A de un agente: enviada -> trabajando -> completada (con hora de cada estado). */
export function lifecycle(a) {
  if (!a.stateLog || !a.stateLog.length) return null;
  return el('span', { class: 'agent-life', 'aria-label': 'Ciclo de vida de la tarea A2A' },
    a.stateLog.map((x, i) => el('span', { class: 'life-step', 'data-state': x.state }, i ? '→ ' : '', `${LIFE[x.state] || x.state}`, x.at ? el('span', { class: 'life-time', text: ` ${clock(x.at)}` }) : null)));
}

/**
 * Franja "Ahora": que hace el agente activo en este instante (accion Java real, quien la decidio, paso y tiempo).
 * En vivo el contador avanza; en una repeticion o un caso terminado el tiempo es el de los eventos registrados.
 */
export function liveNow(vs, { replay = false } = {}) {
  if (!vs.started) return el('p', { class: 'live-now live-idle', text: 'Esperando una investigación…' });
  const id = vs.activeAgent;
  if (!id) {
    const t = vs.lastAt && vs.agents['visual-agent'].startedAt ? fmtElapsed(new Date(vs.lastAt) - new Date(vs.agents['visual-agent'].startedAt)) : '';
    return el('p', { class: 'live-now live-idle', 'aria-live': 'polite', text: vs.finished ? `Investigación completada${t ? ` en ${t}` : ''}` : 'Esperando el siguiente mensaje A2A…' });
  }
  const a = vs.agents[id];
  const last = a.lastAction;
  const live = !replay && !vs.finished && a.startedAt;
  const elapsedMs = a.startedAt ? (live ? Date.now() : new Date(vs.lastAt || a.startedAt).getTime()) - new Date(a.startedAt).getTime() : 0;
  return el('div', { class: 'live-now', 'data-agent': id, 'aria-live': 'polite' },
    character(id, { state: stateOf(vs, id), size: 44 }),
    el('div', { class: 'min-w-0 flex-1' },
      el('p', { class: 'text-lg font-extrabold leading-tight', text: agentLine(vs, id) }),
      last ? el('p', { class: 'break-words text-sm' }, el('span', { class: 'font-mono font-semibold', text: `${last.tool}${last.target ? `(${last.target})` : ''}` }), ` → ${last.observation} `,
        el('span', { class: `chip !py-0 ${last.origin === 'MODEL' ? 'chip-info' : 'chip-muted'}`, text: origin(last.origin) })) : null),
    el('div', { class: 'flex shrink-0 flex-col items-end gap-1' },
      a.calls.length ? el('span', { class: 'chip chip-muted', text: `Paso ${a.calls.length}` }) : null,
      a.startedAt ? el('span', { class: 'chip chip-info font-mono live-timer', 'data-start': String(new Date(a.startedAt).getTime()), 'data-live': live ? '1' : null, text: `⏱ ${fmtElapsed(elapsedMs)}` }) : null));
}
