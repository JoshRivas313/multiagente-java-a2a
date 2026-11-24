// Inspector A2A: muestra, con datos reales de una investigacion, que delego el coordinador, como cambio cada tarea de estado
// y que respondio cada agente. Solo lectura. No inventa nada: si un dato no existe se dice "no registrado".
import { api } from '../api.js';
import { el, clear, icon, stateBox, toast, fmtTime, fmtDateTime } from '../ui.js';
import { displayName } from '../visual/agents.js';
import { fmtMs, TASK_KIND, origin } from '../visual/components.js';
import { buildTraces, summarizeTraces } from '../visual/a2a.js';

const NAME = (id) => (id === 'coordinator' ? 'Coordinador' : displayName(id));
const STATE_CLS = { COMPLETED: 'chip-ok', FAILED: 'chip-bad', WORKING: 'chip-info', SUBMITTED: 'chip-muted' };
const stateChip = (s) => el('span', { class: `chip !py-0 ${STATE_CLS[s] || 'chip-muted'}`, text: s });
const POLL_MS = 3000;

function copyButton(value) {
  return el('button', {
    type: 'button', class: 'btn btn-ghost !min-h-0 !px-2 !py-0.5 text-xs', 'aria-label': `Copiar ${value}`,
    onclick: async () => { try { await navigator.clipboard.writeText(value); toast('Copiado', 'ok'); } catch (e) { toast('No se pudo copiar', 'error'); } },
  }, 'Copiar');
}

const idRow = (label, value) => el('div', { class: 'flex flex-wrap items-center gap-2 border-b border-line/60 py-1.5' },
  el('dt', { class: 'w-28 shrink-0 text-xs font-semibold uppercase tracking-wide text-muted', text: label }),
  el('dd', { class: 'min-w-0 flex-1 break-all font-mono text-sm', text: value || 'no registrado' }), value ? copyButton(value) : null);

const section = (n, title, ...children) => el('section', { class: 'panel space-y-2' },
  el('h3', { class: 'flex items-center gap-2 text-base font-bold' }, el('span', { class: 'a2a-n', 'aria-hidden': 'true', text: String(n) }), title), ...children);

const json = (value) => el('pre', { class: 'a2a-json', tabindex: '0', text: JSON.stringify(value, null, 2) });

export async function renderA2A(root, caseId) {
  const ui = { report: null, events: [], agents: [], runId: null, taskId: null, timer: null, error: null, rawOpen: false };
  const view = el('div', { class: 'a2a-page space-y-4' });
  root.append(view);

  async function load(first) {
    try {
      const [report, events, agents] = await Promise.all([api.caseReport(caseId), api.history(caseId), first ? api.agents().catch(() => []) : Promise.resolve(ui.agents)]);
      ui.report = report; ui.events = events; ui.agents = agents; ui.error = null;
      const runs = report.investigations || [];
      if (!ui.runId || !runs.some((r) => r.id === ui.runId)) ui.runId = (report.latest && report.latest.id) || (runs.length ? runs[runs.length - 1].id : null);
    } catch (e) {
      ui.error = e.message || 'No se pudo cargar la investigación';
    }
    draw();
    schedule();
  }
  function schedule() {
    clearTimeout(ui.timer);
    if (ui.report && ui.report.running) ui.timer = setTimeout(() => load(false), POLL_MS);
  }

  function draw() {
    clear(view);
    if (ui.error && !ui.report) {
      view.append(stateBox('error', 'No se pudo cargar el inspector', ui.error, el('a', { href: '#/', class: 'btn btn-ghost mt-4' }, 'Volver al inicio')));
      return;
    }
    const r = ui.report;
    const runs = r.investigations || [];
    const traces = buildTraces(r.tasks, ui.events, ui.runId);
    const sum = summarizeTraces(traces);
    if (!ui.taskId || !traces.some((t) => t.task.id === ui.taskId)) ui.taskId = traces.length ? traces[0].task.id : null;
    const current = traces.find((t) => t.task.id === ui.taskId) || null;

    view.append(
      el('header', { class: 'flex flex-wrap items-end justify-between gap-3' },
        el('div', {},
          el('a', { href: `#/case/${caseId}`, class: 'text-sm font-semibold text-muted hover:text-ink' }, `← ${r.caseFile.title}`),
          el('h2', { class: 'text-3xl font-black tracking-tight', text: 'Inspector A2A' }),
          el('p', { class: 'max-w-3xl text-muted', text: 'Lo que el coordinador delegó por el protocolo A2A, cómo cambió cada tarea de estado y qué hizo cada agente. Son los datos reales de esta investigación.' })),
        runs.length > 1 ? el('label', { class: 'text-sm font-semibold' }, 'Ejecución ',
          el('select', { class: 'input !w-auto !py-1.5', onchange: (e) => { ui.runId = e.target.value; ui.taskId = null; draw(); } },
            runs.map((x, i) => el('option', { value: x.id, selected: x.id === ui.runId || null, text: `Ejecución ${i + 1} · ${x.status}` })))) : null),
      el('div', { class: 'a2a-summary', role: 'group', 'aria-label': 'Resumen de la ejecución' },
        [['Tareas delegadas', sum.total], ['Completadas', sum.completed], ['Con error', sum.failed], ['Herramientas Java', sum.steps], ['Tiempo en agentes', fmtMs(sum.totalMs)]].map(([k, v]) =>
          el('div', { class: 'a2a-stat' }, el('p', { class: 'a2a-stat-v', text: String(v) }), el('p', { class: 'a2a-stat-k', text: k })))),
      ...(ui.report.running ? [el('p', { class: 'text-sm font-semibold text-primary', role: 'status', text: 'Investigación en curso: la vista se actualiza sola.' })] : []));

    if (!traces.length) {
      view.append(stateBox('empty', 'Esta ejecución todavía no delegó tareas', 'Cuando el coordinador envíe la primera tarea A2A aparecerá aquí.'));
      return;
    }
    view.append(el('div', { class: 'a2a-layout' }, taskList(traces), current ? detail(current) : null));
  }

  function taskList(traces) {
    return el('nav', { class: 'a2a-list', 'aria-label': 'Tareas delegadas por A2A' }, traces.map((t, i) => el('button', {
      type: 'button', class: 'a2a-task', 'aria-pressed': String(t.task.id === ui.taskId), 'data-agent': t.task.agent,
      onclick: () => { ui.taskId = t.task.id; draw(); },
    },
    el('span', { class: 'text-xs font-semibold text-muted', text: `Tarea ${i + 1}` }),
    el('span', { class: 'flex flex-wrap items-center justify-between gap-2' }, el('span', { class: 'font-bold', text: NAME(t.task.agent) }), stateChip(t.task.state)),
    el('span', { class: 'text-sm', text: `${TASK_KIND[t.task.kind] || t.task.kind}${t.task.round ? ` · ronda ${t.task.round}` : ''}` }),
    el('span', { class: 'font-mono text-xs text-muted', text: `${fmtMs(t.durationMs)} · ${t.steps.length} herramienta${t.steps.length === 1 ? '' : 's'}` }))));
  }

  function lifecycle(t) {
    if (!t.transitions.length) return el('p', { class: 'text-sm text-muted', text: 'No se registraron cambios de estado para esta tarea.' });
    return el('ol', { class: 'a2a-life', 'aria-label': 'Ciclo de vida de la tarea' }, t.transitions.map((x, i) => el('li', { class: 'a2a-life-step', 'data-state': x.state },
      el('span', { class: 'a2a-life-dot', 'aria-hidden': 'true' }),
      stateChip(x.state),
      el('span', { class: 'font-mono text-xs text-muted', text: fmtTime(x.at) }),
      el('span', { class: 'font-mono text-sm font-semibold', text: i === 0 ? 'inicio' : `+${fmtMs(x.sincePrevMs)}` }))));
  }

  function work(t) {
    const info = t.task.agent === 'visual-agent'
      ? 'El agente visual hace una sola llamada a Gemma multimodal (sin ciclo ReAct) y Java valida la salida.'
      : 'Ciclo ReAct: Gemma propone la herramienta, Java la ejecuta. Si Gemma omite una verificación obligatoria, Java la completa y se marca como "Java completó".';
    return [el('p', { class: 'text-sm text-muted', text: info }),
      t.steps.length ? el('ol', { class: 'space-y-1.5' }, t.steps.map((s) => el('li', { class: 'a2a-step' },
        icon(s.success ? 'check' : 'alert', `mt-0.5 h-4 w-4 shrink-0 ${s.success ? 'text-ok' : 'text-warn'}`),
        el('span', { class: 'min-w-0 break-words text-sm' },
          el('span', { class: 'font-mono text-xs text-muted', text: `${s.n}. ` }), el('span', { class: 'font-mono font-semibold', text: `${s.tool}${s.target ? `(${s.target})` : ''}` }), ` → ${s.observation}`,
          s.objective ? el('span', { class: 'block text-xs text-muted', text: s.objective }) : null),
        el('span', { class: 'ml-auto flex shrink-0 items-center gap-1.5' },
          s.origin ? el('span', { class: `chip !py-0 ${s.origin === 'MODEL' ? 'chip-info' : 'chip-muted'}`, text: origin(s.origin) }) : null,
          el('span', { class: 'font-mono text-xs text-muted', text: fmtMs(s.durationMs) }))))) : el('p', { class: 'text-sm', text: 'No hay herramientas Java registradas para esta tarea.' })];
  }

  function reply(t) {
    const tk = t.task;
    return [
      tk.summary ? el('p', { class: 'text-base font-semibold', text: tk.summary }) : null,
      t.partial ? el('p', { class: 'text-sm text-muted', text: t.partial }) : null,
      t.findings ? el('p', { class: 'text-sm', text: `Hallazgos reportados por este agente: ${t.findings}` }) : null,
      tk.error ? el('div', { class: 'rounded-xl border border-bad/50 bg-bad/5 p-3 text-sm' },
        el('p', { class: 'font-semibold text-bad', text: 'La tarea terminó con error.' }),
        el('p', { class: 'mt-1 break-words font-mono text-xs', text: tk.error })) : null,
      !tk.summary && !tk.error && !t.partial ? el('p', { class: 'text-sm text-muted', text: 'La tarea todavía no devolvió un resultado.' }) : null];
  }

  function card(agentId) {
    const a = (ui.agents || []).find((x) => x.id === agentId);
    if (!a) return el('p', { class: 'text-sm text-muted', text: 'No se pudo consultar la Agent Card en este momento.' });
    return el('dl', {}, idRow('Nombre', a.name), idRow('Endpoint', a.url), idRow('Agent Card', `${a.url}/.well-known/agent-card.json`),
      idRow('Protocolo', a.protocolVersion ? `A2A ${a.protocolVersion} · JSON-RPC` : null), idRow('Skills', (a.skills || []).join(', ')),
      idRow('Disponible ahora', a.available ? 'sí' : `no${a.error ? ` (${a.error})` : ''}`));
  }

  function detail(t) {
    const tk = t.task;
    const raw = el('details', { class: 'result-det', open: ui.rawOpen || null },
      el('summary', { text: `Eventos crudos de esta tarea (${t.events.length})` }),
      el('div', { class: 'result-det-body' }, json(t.events.map((e) => ({ id: e.id, type: e.type, at: e.at, message: e.message, payload: e.payload })))));
    raw.addEventListener('toggle', () => { ui.rawOpen = raw.open; });
    return el('div', { class: 'a2a-detail space-y-3', 'aria-live': 'polite' },
      el('div', { class: 'flex flex-wrap items-center gap-2' },
        el('h3', { class: 'text-2xl font-black', text: `${NAME(tk.agent)} · ${TASK_KIND[tk.kind] || tk.kind}${tk.round ? ` (ronda ${tk.round})` : ''}` }),
        stateChip(t.terminal), el('span', { class: 'font-mono text-sm text-muted', text: fmtMs(t.durationMs) })),
      section(1, `Delegación: Coordinador → ${NAME(tk.agent)}`,
        t.delegation ? el('p', { class: 'text-base', text: t.delegation.message.replace(/^Delegacion A2A a [\w-]+: /, '') }) : el('p', { class: 'text-sm text-muted', text: 'No se registró el mensaje de delegación.' }),
        t.delegation && t.delegation.payload ? el('div', {}, el('p', { class: 'mb-1 text-xs font-semibold uppercase tracking-wide text-muted', text: 'Parámetros enviados' }), json(t.delegation.payload)) : null),
      section(2, 'Ciclo de vida de la tarea', lifecycle(t)),
      section(3, `Trabajo de ${NAME(tk.agent)}`, ...work(t)),
      section(4, `Respuesta a ${NAME('coordinator')}`, ...reply(t)),
      section(5, 'Identificadores A2A', el('dl', {}, idRow('Task id', tk.a2aTaskId), idRow('Context id', tk.contextId), idRow('Correlación', tk.correlationId), idRow('Creada', fmtDateTime(tk.createdAt)))),
      section(6, 'Agent Card del agente', card(tk.agent)),
      raw);
  }

  draw0();
  function draw0() { view.append(el('div', { class: 'skeleton h-40 w-full', role: 'status', 'aria-label': 'Cargando' })); }
  await load(true);
  return () => clearTimeout(ui.timer);
}
