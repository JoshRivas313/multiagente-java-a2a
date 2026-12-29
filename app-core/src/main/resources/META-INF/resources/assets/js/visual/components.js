// Componentes compartidos entre las etapas y el Inspector A2A: una sola implementacion por pieza.
import { el, icon, agentBadge, fmtTime } from '../ui.js';
import { IDENTITY, character, displayName } from './agents.js';
import { shortName } from './prefs.js';
import { agentLine } from './narrative.js';
import { characterState as stateOf } from './agents.js';
import { KINDS, summarizeLedger, headline } from './javaledger.js';
import { GLOSSARY } from './glossary.js';
import { toast } from '../ui.js';

export const EVENT_LABEL = {
  INVESTIGATION_STARTED: 'Inicio', TASK_CREATED: 'Tarea creada', AGENT_STARTED: 'Agente en marcha', A2A_DELEGATION: 'Delegación A2A', LOCAL_CALL: 'Llamada interna',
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

/** Pasos ReAct agrupados por herramienta+objetivo. Componente de la etapa 3; no se pierde ninguna observacion. */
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
 * `detailed`: pasos visibles con objetivo y duracion y tareas A2A reales.
 */
export function agentPanel(vs, id, { tasks = null, detailed = false, compact = false, open = false, onToggle = null } = {}) {
  const a = vs.agents[id];
  const idn = IDENTITY[id];
  const working = a.status === 'working' || a.status === 'delegated';
  const mine = tasks ? tasks.filter((t) => t.agent === id) : [];
  const last = mine[mine.length - 1];
  const result = a.status === 'failed' ? 'La tarea falló.' : a.status === 'done' ? (last && last.summary) || 'Tarea completada.' : working ? 'En curso: aún no hay conclusión.' : 'Todavía no recibió tareas.';
  const head = el('div', { class: 'flex flex-wrap items-center gap-2' }, el('p', { class: 'text-lg font-extrabold', text: displayName(id) }), el('span', { class: 'text-sm text-muted', text: idn.role }),
    a.round ? el('span', { class: 'chip chip-muted', text: `Ronda ${a.round}` }) : null, a.a2aState ? el('span', { class: 'chip chip-info', text: `${a.transport === 'LOCAL' ? 'Interno' : 'A2A'} ${a.a2aState}` }) : null);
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

/**
 * Panel "Gemma propone · Java ejecuta": cada fila muestra lo que pidio Gemma (izquierda) y lo que Java hizo con ello (derecha).
 * `rows` sale de javaledger.js (eventos TOOL_CALL reales). Las filas nuevas entran con animacion una sola vez (st.revealed).
 */
const SHORT = {
  executed: { icon: '✓', text: 'Java ejecutó', filter: 'Ejecutados' },
  rejected: { icon: '✕', text: 'Rechazado: repetido', filter: 'Rechazados' },
  failed: { icon: '!', text: 'Falló al ejecutar', filter: 'Fallidos' },
  completed: { icon: '+', text: 'Completado por Java', filter: 'Completados' },
};

export function javaLedger(items, st, rerender) {
  st.console = st.console || { messages: false, json: false };
  const ui = st.console;
  ui.filter = ui.filter || 'all';
  st.rowOpen = st.rowOpen || new Set();
  const rows = items.filter((i) => i.item === 'step');
  const c = summarizeLedger(rows);

  const chip = (key, label, n) => el('button', { type: 'button', class: 'ledger-chip', 'data-kind': key, 'aria-pressed': String(ui.filter === key),
    onclick: () => { ui.filter = ui.filter === key ? 'all' : key; rerender(); } }, label, el('strong', { text: String(n) }));
  const filters = el('div', { class: 'ledger-filters', role: 'group', 'aria-label': 'Filtrar pasos' },
    chip('all', 'Todos', rows.length),
    Object.keys(SHORT).filter((k) => c[k] || k !== 'failed').map((k) => chip(k, SHORT[k].filter, c[k])));

  const toggle = (label, on, fn, hint) => el('button', { type: 'button', class: 'btn btn-ghost !min-h-0 !px-3 !py-1', 'aria-pressed': String(on), title: hint, onclick: fn }, label);
  const bar = el('div', { class: 'console-bar' },
    el('div', { class: 'flex flex-wrap gap-2' },
      toggle('Mostrar JSON', ui.json, () => { ui.json = !ui.json; rerender(); }, 'Abre cada fila con el evento original tal como lo registró el backend'),
      toggle('Incluir mensajes A2A', ui.messages, () => { ui.messages = !ui.messages; rerender(); }, 'Mezcla en la línea de tiempo los mensajes entre el coordinador y los agentes')),
    el('button', { type: 'button', class: 'btn btn-ghost !min-h-0 !px-3 !py-1', onclick: () => copyJson(JSON.stringify(items.map((i) => i.raw || JSON.parse(i.json)), null, 2)) }, 'Copiar todo (JSON)'));

  const json = (key, text) => (ui.json
    ? el('pre', { class: 'json-pre json-inline', tabindex: '0', text })
    : jsonToggle(key, text, st, 'Ver JSON'));
  const feed = el('ol', { class: 'ledger-feed', 'aria-label': 'Pasos propuestos por Gemma, respuesta de Java y mensajes A2A', tabindex: '0' });
  let lastRound = 0;
  let shown = 0;
  items.forEach((r) => {
    if (r.item === 'step' && ui.filter !== 'all' && r.kind !== ui.filter) return;
    const isNew = !st.revealed.has(r.key);
    st.revealed.add(r.key);
    if (r.item === 'msg') {
      feed.append(el('li', { class: `ledger-msg ${isNew ? 'reveal' : ''}` },
        el('div', { class: 'console-head' },
          el('time', { text: fmtTime(r.at) }), el('span', { class: 'chip chip-muted !py-0', text: EVENT_LABEL[r.type] || r.type }),
          el('span', { class: 'console-agent', text: IDENTITY[r.agent] ? shortName(r.agent) : (r.agent || '') }), el('code', { class: 'console-brief', text: r.brief })),
        json(r.key, r.json)));
      return;
    }
    if (r.round > 1 && r.round > lastRound) feed.append(el('li', { class: 'round-divider', role: 'separator' }, el('span', { text: `Ronda ${r.round}` })));
    if (r.round) lastRound = Math.max(lastRound, r.round);
    shown += 1;
    feed.append(ledgerStepRow(r, isNew, json, st));
  });
  if (!shown) feed.append(el('li', { class: 'p-2 text-sm text-muted', text: rows.length ? 'Ningún paso de este tipo.' : 'Aún no hay pasos: aparecerán cuando un agente use una herramienta Java.' }));
  return el('div', { class: 'ledger' }, el('p', { class: 'ledger-headline', text: headline(c) }), filters, bar, feed);
}

/** Un paso en una sola linea; el detalle (objetivo, observacion y JSON) se despliega al pulsarla. */
function ledgerStepRow(r, isNew, json, st) {
  const s = SHORT[r.kind];
  const call = r.target === '' ? r.tool : `${r.tool}(${r.target})`;
  const open = st.console.json || st.rowOpen.has(r.key);
  return el('li', { class: `ledger-row ${isNew ? 'reveal' : ''}`, 'data-kind': r.kind, 'data-agent': IDENTITY[r.agent] ? r.agent : null },
    el('details', { open: open ? true : null, ontoggle: (e) => {
      if (e.target !== e.currentTarget || st.console.json) return;
      if (e.currentTarget.open) st.rowOpen.add(r.key); else st.rowOpen.delete(r.key);
    } },
    el('summary', {},
      el('span', { class: 'ledger-who', text: IDENTITY[r.agent] ? shortName(r.agent) : (r.agent || '') }),
      el('span', { class: 'ledger-ask', text: r.kind === 'completed' ? 'No lo pidió' : 'Gemma pidió' }),
      el('code', { class: 'ledger-call', text: call }),
      el('span', { class: 'ledger-verdict' }, el('span', { 'aria-hidden': 'true', text: s.icon }), s.text)),
    el('div', { class: 'ledger-detail' },
      r.objective ? el('p', {}, el('strong', { text: r.kind === 'completed' ? 'Motivo: ' : 'Objetivo de Gemma: ' }), r.objective) : null,
      r.observation ? el('p', {}, el('strong', { text: `${KINDS[r.kind].label}. ` }), r.observation) : el('p', {}, el('strong', { text: KINDS[r.kind].label })),
      r.durationMs > 0 ? el('p', { class: 'ledger-ms', text: fmtMs(r.durationMs) }) : null,
      json(r.key, JSON.stringify(r.raw, null, 2)))));
}

/** Glosario plegable con los terminos tecnicos de la etapa 3 (A2A, ReAct, ronda...). */
export function glossaryBox() {
  return el('details', { class: 'ledger-help' },
    el('summary', { text: '¿Qué significa cada término?' }),
    el('dl', {}, GLOSSARY.map((g) => el('div', {}, el('dt', { text: g.term }), el('dd', { text: g.text })))));
}

// ---------------------------------------------------------------------------------------------- JSON real
async function copyJson(text) {
  try { await navigator.clipboard.writeText(text); toast('Copiado', 'ok'); } catch (e) { toast('No se pudo copiar', 'error'); }
}

/** Despliega el JSON original de un evento. El estado abierto vive en `st.jsonOpen` para sobrevivir a cada repintado. */
export function jsonToggle(key, text, st, label) {
  st.jsonOpen = st.jsonOpen || new Set();
  return el('details', { class: 'json-toggle', open: st.jsonOpen.has(key) ? true : null, ontoggle: (e) => { if (e.target.open) st.jsonOpen.add(key); else st.jsonOpen.delete(key); } },
    el('summary', { text: label }),
    el('div', { class: 'json-toggle-body' },
      el('button', { type: 'button', class: 'btn btn-ghost !min-h-0 !px-2.5 !py-1', 'aria-label': 'Copiar JSON', onclick: () => copyJson(text) }, 'Copiar'),
      el('pre', { class: 'json-pre', tabindex: '0', text })));
}
