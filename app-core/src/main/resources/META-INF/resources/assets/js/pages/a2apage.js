// Inspector A2A: cuenta, con datos reales de una investigacion, la historia de cada tarea delegada:
// el coordinador delega -> el agente recibe -> trabaja (Gemma propone, Java valida y ejecuta) -> devuelve el resultado.
// Solo lectura. No inventa nada: si un dato no existe se dice "no registrado". La reproduccion solo anima eventos reales, en su orden.
import { api } from '../api.js';
import { el, clear, icon, stateBox, toast, fmtTime, fmtDateTime } from '../ui.js';
import { character, displayName, IDENTITY } from '../visual/agents.js';
import { fmtMs, TASK_KIND } from '../visual/components.js';
import { buildTraces, summarizeTraces, stateInfo, isTerminal, controlOutcome, groupSteps, describeParams, purposeOf, replaySteps, replayView, replayDelay } from '../visual/a2a.js';
import { caseHeader } from './casenav.js';

const NAME = (id) => (id === 'coordinator' ? 'Coordinador' : displayName(id));
const POLL_MS = 3000;
const TONE_CHIP = { ok: 'chip-ok', bad: 'chip-bad', warn: 'chip-warn', info: 'chip-info', muted: 'chip-muted' };
const reducedMotion = () => window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;

const stateChip = (s) => el('span', { class: `chip ${TONE_CHIP[stateInfo(s).tone]}`, text: s });

/** Copia al portapapeles; si la API moderna no esta permitida (contextos restringidos) usa el metodo clasico. Avisa el resultado real. */
async function copyText(value) {
  try {
    await navigator.clipboard.writeText(value);
    toast('Copiado', 'ok');
    return;
  } catch (e) { /* se intenta el respaldo */ }
  const area = el('textarea', { 'aria-hidden': 'true', tabindex: '-1', style: 'position:fixed;left:-9999px;top:0;opacity:0' });
  area.value = value;
  document.body.append(area);
  area.select();
  let ok = false;
  try { ok = document.execCommand('copy'); } catch (e) { ok = false; }
  area.remove();
  toast(ok ? 'Copiado' : 'No se pudo copiar', ok ? 'ok' : 'error');
}
const copyButton = (value, what) => el('button', { type: 'button', class: 'btn btn-ghost !min-h-0 !px-2.5 !py-1 text-sm', 'aria-label': `Copiar ${what || value}`, onclick: () => copyText(value) }, 'Copiar');

const idRow = (label, value) => el('div', { class: 'insp-id' },
  el('dt', { text: label }), el('dd', { class: 'font-mono', text: value || 'no registrado' }), value ? copyButton(value, label) : null);

function jsonBlock(value, what) {
  const text = JSON.stringify(value, null, 2);
  return el('div', { class: 'space-y-1.5' },
    el('div', { class: 'flex items-center justify-between gap-2' }, el('span', { class: 'text-sm font-semibold text-muted', text: what }), copyButton(text, what)),
    el('pre', { class: 'insp-json', tabindex: '0', text: text }));
}

const sectionTitle = (n, title, hint) => el('div', { class: 'insp-title' },
  el('span', { class: 'insp-n', 'aria-hidden': 'true', text: String(n) }), el('h3', { text: title }), hint ? el('span', { class: 'insp-hint', text: hint }) : null);

/** Estado visual del personaje segun el estado A2A real que ya se mostro. */
function actorState(stateName, delegated) {
  if (!delegated) return 'idle';
  switch (stateName) {
    case 'SUBMITTED': return 'receiving';
    case 'WORKING': return 'working';
    case 'COMPLETED': return 'done';
    case 'FAILED': case 'REJECTED': return 'error';
    case 'CANCELED': case 'INPUT_REQUIRED': case 'AUTH_REQUIRED': return 'review';
    default: return 'receiving';
  }
}

export async function renderA2A(root, caseId) {
  const ui = { report: null, events: [], agents: [], runId: null, taskId: null, timer: null, error: null, open: new Set(), play: null };
  const view = el('div', { class: 'insp-page space-y-5' });
  root.append(view);

  // ------------------------------------------------------------------------------------------ datos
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

  // ------------------------------------------------------------------------------------------ reproduccion
  function stopPlay(redraw = true) {
    if (ui.play) clearTimeout(ui.play.timer);
    ui.play = null;
    if (redraw) draw();
  }
  function startPlay(t) {
    stopPlay(false);
    const steps = replaySteps(t);
    if (!steps.length) return;
    ui.play = { taskId: t.task.id, steps, k: 0, timer: null };
    draw();
    advance();
  }
  function advance() {
    const p = ui.play;
    if (!p) return;
    if (p.k >= p.steps.length) {
      p.timer = setTimeout(() => stopPlay(), 1800);          // mantiene el resultado final un instante y vuelve a la vista completa
      return;
    }
    const delay = p.k === 0 ? 600 : replayDelay(p.steps[p.k - 1], p.steps[p.k], reducedMotion());
    p.timer = setTimeout(() => { p.k += 1; draw(); advance(); }, delay);
  }

  // ------------------------------------------------------------------------------------------ piezas
  function disclose(key, summary, body, cls = '') {
    const d = el('details', { class: `insp-det ${cls}`, open: ui.open.has(key) || null }, el('summary', {}, ...summary), el('div', { class: 'insp-det-body' }, ...body));
    d.addEventListener('toggle', () => { if (d.open) ui.open.add(key); else ui.open.delete(key); });
    return d;
  }

  function metrics(sum, investigationMs) {
    const big = (label, value, note) => el('div', { class: 'insp-metric' }, el('p', { class: 'insp-metric-v', text: String(value) }), el('p', { class: 'insp-metric-k', text: label }), note ? el('p', { class: 'insp-metric-n', text: note }) : null);
    const small = (label, value) => el('span', { class: 'insp-mini' }, el('strong', { text: String(value) }), ` ${label}`);
    return el('section', { class: 'space-y-2', 'aria-label': 'Resumen de la ejecución' },
      el('div', { class: 'insp-metrics' },
        big('Tareas A2A delegadas', sum.total), big('Tareas completadas', `${sum.completed} de ${sum.total}`),
        big('Tiempo de trabajo de los agentes', fmtMs(sum.totalMs), 'Suma de lo que trabajó cada agente; no es la duración de la investigación.')),
      el('p', { class: 'insp-minis' }, small('con error', sum.failed), small('pasos con herramientas Java', sum.steps),
        investigationMs != null ? small('duración total de la investigación', fmtMs(investigationMs)) : null));
  }

  function taskItem(t, i) {
    const a = t.task.agent;
    const info = stateInfo(t.terminal);
    return el('button', { type: 'button', class: 'insp-task', 'aria-pressed': String(t.task.id === ui.taskId), 'data-agent': a, onclick: () => { stopPlay(false); ui.taskId = t.task.id; draw(); } },
      character(a, { state: actorState(t.terminal, true), size: 46 }),
      el('span', { class: 'insp-task-body' },
        el('span', { class: 'insp-task-top' }, el('strong', { text: NAME(a) }), el('span', { class: `chip !py-0 ${TONE_CHIP[info.tone]}`, text: t.terminal })),
        el('span', { class: 'insp-task-sub', text: `${TASK_KIND[t.task.kind] || t.task.kind}${t.task.round ? ` · ronda ${t.task.round}` : ''}` }),
        el('span', { class: 'insp-task-dur', text: `Tarea ${i + 1} · ${t.durationMs != null ? fmtMs(t.durationMs) : 'duración no registrada'}` })));
  }

  function taskPicker(traces) {
    const label = (t, i) => `${i + 1}. ${NAME(t.task.agent)} · ${TASK_KIND[t.task.kind] || t.task.kind}${t.task.round ? ` · ronda ${t.task.round}` : ''} · ${t.terminal}${t.durationMs != null ? ` · ${fmtMs(t.durationMs)}` : ''}`;
    return [
      el('nav', { class: 'insp-list', 'aria-label': 'Tareas delegadas por A2A' }, traces.map(taskItem)),
      el('label', { class: 'insp-select-wrap' }, el('span', { text: 'Tarea A2A' }),
        el('select', { class: 'input insp-select', onchange: (e) => { stopPlay(false); ui.taskId = e.target.value; draw(); } },
          traces.map((t, i) => el('option', { value: t.task.id, selected: t.task.id === ui.taskId || null, text: label(t, i) })))),
    ];
  }

  // 1. Delegacion: Coordinador -> Delegacion A2A -> Agente
  function scene(t, rv) {
    const tk = t.task;
    const playing = !!rv;
    const delegated = playing ? rv.delegated : true;
    const stateName = playing ? rv.state : t.terminal;
    const returned = playing ? rv.returned : isTerminal(t.terminal);
    const phase = playing ? rv.phase : 'static';
    const purpose = purposeOf(t);
    const dur = playing ? (rv.statesShown ? t.transitions[rv.statesShown - 1].sinceStartMs : null) : t.durationMs;
    // El agente solo reacciona cuando recibe la tarea (estado A2A registrado), no en el instante en que el coordinador la envia.
    const received = !!stateName;
    const aState = received ? actorState(stateName, true) : 'idle';
    const outActive = phase === 'delegating';
    const backActive = phase === 'returning';
    const info = stateName ? stateInfo(stateName) : null;
    const lane = (dir, active, ...children) => el('div', { class: 'insp-lane', 'data-dir': dir, 'data-active': String(active) }, ...children,
      el('span', { class: 'insp-track', 'aria-hidden': 'true' }, el('span', { class: 'insp-packet' })));
    return el('div', { class: 'insp-scene', 'data-phase': phase, role: 'group',
      'aria-label': `Coordinador delega a ${NAME(tk.agent)}${purpose ? `: ${purpose}` : ''}. Estado A2A: ${stateName || 'sin respuesta todavía'}.` },
    el('div', { class: 'insp-actor', 'data-role': 'coordinator', 'data-active': String(phase === 'ready' || phase === 'delegating') },
      el('span', { class: 'insp-coord-icon' }, icon('radar', 'h-12 w-12')),
      el('strong', { class: 'insp-actor-name', text: 'Coordinador' }), el('span', { class: 'insp-actor-sub', text: 'app-core · Spring Boot' })),
    el('div', { class: 'insp-lanes' },
      lane('out', outActive,
        el('span', { class: 'insp-lane-k', text: 'Delegación A2A →' }),
        el('span', { class: 'insp-lane-v', text: delegated ? (purpose ? `«${purpose}»` : 'Mensaje de delegación no registrado') : 'Esperando la delegación…' })),
      lane('back', backActive,
        el('span', { class: 'insp-lane-k', text: '← Resultado' }),
        el('span', { class: 'insp-lane-v insp-clamp', title: tk.summary || null }, returned ? [stateChip(stateName), tk.summary && !playing ? ` ${tk.summary}` : (playing && tk.summary ? ` ${tk.summary}` : '')] : (delegated ? 'Aún sin respuesta del agente' : '')))),
    el('div', { class: 'insp-actor', 'data-role': 'agent', 'data-agent': tk.agent, 'data-active': String(received && !returned) },
      character(tk.agent, { state: aState, size: 118 }),
      el('strong', { class: 'insp-actor-name', text: NAME(tk.agent) }),
      el('span', { class: 'insp-actor-sub', text: IDENTITY[tk.agent] ? IDENTITY[tk.agent].role : 'Agente A2A' }),
      info ? el('span', { class: `chip ${TONE_CHIP[info.tone]}`, text: `${stateName} · ${info.gloss}` }) : el('span', { class: 'chip chip-muted', text: 'sin estado todavía' })),
    el('ul', { class: 'insp-facts', 'aria-label': 'Datos de la tarea' },
      el('li', {}, el('span', { text: 'Tipo' }), el('strong', { text: TASK_KIND[tk.kind] || tk.kind })),
      el('li', {}, el('span', { text: 'Ronda' }), el('strong', { text: tk.round ? String(tk.round) : '—' })),
      el('li', {}, el('span', { text: 'Estado' }), el('strong', { text: stateName || '—' })),
      el('li', {}, el('span', { text: 'Duración' }), el('strong', { text: dur != null ? fmtMs(dur) : 'no registrada' }))));
  }

  function replayBar(t, rv) {
    const p = ui.play;
    if (!p || !rv) {
      return el('div', { class: 'insp-replay' },
        el('button', { type: 'button', class: 'btn btn-primary !min-h-0 !px-4 !py-2', onclick: () => startPlay(t) }, '▶ Reproducir esta delegación'),
        el('span', { class: 'text-sm text-muted', text: 'Reproduce los eventos reales de la tarea en su orden; no vuelve a llamar a ningún agente.' }));
    }
    const last = rv.last;
    const what = !last ? 'preparando' : last.phase === 'delegate' ? 'delegación enviada' : last.phase === 'state' ? `estado ${last.state}` : last.phase === 'tool' ? 'herramienta Java ejecutada' : last.phase === 'finding' ? 'hallazgo devuelto' : last.phase === 'result' ? 'resultado parcial' : 'error';
    return el('div', { class: 'insp-replay' },
      el('button', { type: 'button', class: 'btn btn-ghost !min-h-0 !px-4 !py-2', onclick: () => stopPlay() }, '■ Detener'),
      el('span', { class: 'text-sm font-semibold', role: 'status', 'aria-live': 'polite', text: `Reproducción: paso ${rv.k} de ${p.steps.length} · ${what}` }));
  }

  // 2. Ciclo de vida
  function lifecycle(t, rv) {
    if (!t.transitions.length) return el('p', { class: 'text-base text-muted', text: 'No se registraron cambios de estado para esta tarea.' });
    const shown = rv ? rv.statesShown : t.transitions.length;
    return el('div', {},
      el('ol', { class: 'insp-timeline', 'aria-label': 'Ciclo de vida de la tarea' }, t.transitions.map((x, i) => {
        const info = stateInfo(x.state);
        const reached = i < shown;
        return el('li', { class: 'insp-node', 'data-tone': info.tone, 'data-reached': String(reached), 'aria-current': rv && i === shown - 1 ? 'step' : null },
          el('span', { class: 'insp-dot', 'aria-hidden': 'true', text: reached ? info.glyph : '' }),
          el('strong', { class: 'insp-node-state', text: x.state }),
          el('span', { class: 'insp-node-gloss', text: info.gloss }),
          reached ? el('span', { class: 'insp-node-time' }, fmtTime(x.at)) : el('span', { class: 'insp-node-time', text: 'pendiente' }),
          reached ? el('span', { class: 'insp-node-delta', text: i === 0 ? 'inicio' : `+${fmtMs(x.sincePrevMs)}${isTerminal(x.state) ? ` · total ${fmtMs(x.sinceStartMs)}` : ''}` }) : null);
      })),
      t.open && !rv ? el('p', { class: 'mt-2 text-sm text-muted', text: 'Esta tarea no tiene un estado final registrado: sigue en curso o no se guardó.' }) : null);
  }

  // 3. Resultado devuelto
  function result(t, rv) {
    const tk = t.task;
    if (rv && !rv.result) return el('p', { class: 'text-base text-muted', role: 'status', text: 'Esperando la respuesta del agente…' });
    const stateName = rv ? rv.state : t.terminal;
    const findingsShown = rv ? rv.findings : t.findings;
    const list = t.findingList.slice(0, findingsShown);
    const recorded = {
      state: t.terminal, summary: tk.summary || null, error: tk.error || null, a2aTaskId: tk.a2aTaskId, contextId: tk.contextId, resultadoParcial: t.partial || null,
    };
    return el('div', { class: 'space-y-3' },
      el('div', { class: 'insp-result-main' },
        el('div', { class: 'flex flex-wrap items-center gap-2' }, stateName ? stateChip(stateName) : null,
          t.findings ? el('span', { class: 'chip chip-muted', text: `${findingsShown} hallazgo${findingsShown === 1 ? '' : 's'} enviado${findingsShown === 1 ? '' : 's'}` }) : null),
        el('p', { class: 'insp-result-v', text: tk.summary || (tk.error ? 'La tarea terminó con error.' : 'La tarea no devolvió un resumen.') }),
        tk.error ? el('div', { class: 'insp-err', role: 'alert' }, el('strong', { text: 'Error de la tarea. ' }), 'Detalle técnico en Trazabilidad A2A.') : null),
      list.length ? el('div', {}, el('p', { class: 'insp-sub', text: 'Resultado concreto enviado al coordinador' }),
        el('ul', { class: 'insp-findings' }, list.map((f) => el('li', {},
          f.status ? el('span', { class: `chip !py-0 ${f.status === 'CONFIRMED' ? 'chip-ok' : f.status === 'REFUTED' ? 'chip-bad' : f.status === 'SUSPICIOUS' ? 'chip-warn' : 'chip-muted'}`, text: f.status }) : null,
          el('span', { class: 'min-w-0 break-words font-semibold', text: f.subject || 'sin sujeto' }),
          f.risk ? el('span', { class: 'font-mono text-sm text-muted', text: `riesgo ${f.risk}` }) : null)))) : null,
      t.partial ? el('div', {}, el('p', { class: 'insp-sub', text: 'Resumen narrativo del agente' }), el('p', { class: 'insp-narr', text: t.partial })) : null,
      disclose('record', [el('span', { text: 'Respuesta registrada por el coordinador' })], [jsonBlock(recorded, 'Respuesta registrada')]));
  }

  // 4. Herramientas: Gemma propone, Java valida y ejecuta
  function stepRow(s) {
    const c = controlOutcome(s);
    return el('details', { class: 'insp-step', 'data-outcome': c.key },
      el('summary', {},
        icon(c.tone === 'ok' ? 'check' : 'alert', `insp-step-ic tone-${c.tone}`),
        el('span', { class: 'insp-step-main' },
          el('span', { class: 'insp-step-tool', text: `${s.tool}${s.target ? `(${s.target})` : ''}` }),
          el('span', { class: 'insp-step-obs', text: s.observation || 'sin observación' })),
        el('span', { class: 'insp-tags' },
          s.origin ? el('span', { class: `chip !py-0 ${s.origin === 'MODEL' ? 'chip-info' : 'chip-muted'}`, title: 'Quién propuso la acción', text: s.origin === 'MODEL' ? 'MODEL · Gemma propuso' : 'GUARD · Java propuso' }) : null,
          el('span', { class: `chip !py-0 ${TONE_CHIP[c.tone]}`, title: 'Qué hizo el control Java', text: c.label }),
          el('span', { class: 'font-mono text-sm text-muted', text: s.durationMs != null ? fmtMs(s.durationMs) : '' }))),
      el('div', { class: 'insp-step-body' },
        el('dl', {},
          idRow('Paso', s.n != null ? String(s.n) : null), idRow('Objetivo', s.objective), idRow('Observación completa', s.observation),
          idRow('Origen de la propuesta', s.origin ? (s.origin === 'MODEL' ? 'MODEL: la propuso Gemma' : 'GUARD: la propuso Java para completar una verificación obligatoria') : null),
          idRow('Control Java', c.detail), idRow('Hora', fmtTime(s.at)))));
  }

  function tools(t, rv) {
    const tk = t.task;
    const visual = tk.agent === 'visual-agent';
    const steps = rv ? t.steps.slice(0, rv.tools) : t.steps;
    const groups = groupSteps(steps);
    return el('div', { class: 'space-y-3' },
      el('p', { class: 'insp-principle' }, el('strong', { text: 'Gemma propone.' }), ' ', el('strong', { text: 'Java valida y ejecuta.' }),
        el('span', { class: 'insp-principle-sub', text: visual
          ? 'Lumen hace una sola llamada a Gemma multimodal (sin ciclo ReAct); Java valida lo que devuelve.'
          : 'Origen = quién propuso la acción (MODEL o GUARD). Control Java = qué pasó después: ejecutada, evitada, rechazada o completada.' })),
      steps.length
        ? el('ol', { class: 'space-y-2' }, groups.map((g) => (g.steps.length === 1
          ? el('li', {}, stepRow(g.steps[0]))
          : el('li', {}, disclose(`group:${g.key}`,
            [icon('refresh', 'h-5 w-5 text-primary'), el('span', { class: 'insp-step-tool', text: `${g.tool}${g.target ? `(${g.target})` : ''}` }),
              el('span', { class: 'chip chip-muted !py-0', text: `${g.steps.length} propuestas` }),
              ...Object.entries(g.outcomes).map(([k, n]) => el('span', { class: 'text-sm text-muted', text: `${n} ${{ executed: 'ejecutada', 'blocked-repeat': 'evitada por Java', 'java-completed': 'completada por Java', rejected: 'rechazada', 'java-failed': 'fallida' }[k] || k}` }))],
            [el('ol', { class: 'space-y-2' }, g.steps.map((s) => el('li', {}, stepRow(s))))], 'insp-group')))))
        : el('p', { class: 'text-base text-muted', text: visual ? 'Esta tarea no usa herramientas Java: es una única llamada a Gemma.' : (rv ? 'Todavía no se ejecutó ninguna herramienta.' : 'No hay herramientas Java registradas para esta tarea.') }));
  }

  // 5. Parametros
  function params(t) {
    const payload = t.delegation && t.delegation.payload;
    const rows = describeParams(payload);
    const brief = rows.length ? rows.map((r) => `${r.label}: ${r.value}`).join(' · ') : 'sin parámetros registrados';
    return disclose('params', [el('strong', { text: 'Parámetros enviados' }), el('span', { class: 'insp-det-brief', text: brief })],
      payload
        ? [el('dl', {}, rows.map((r) => idRow(r.label, r.value))),
          jsonBlock(payload, 'JSON registrado en el evento de delegación')]
        : [el('p', { class: 'text-base text-muted', text: 'No se registraron parámetros para esta delegación.' })]);
  }

  // 6. Agent Card
  function agentCard(agentId) {
    const a = (ui.agents || []).find((x) => x.id === agentId);
    if (!a) {
      return el('section', { class: 'insp-card' }, el('p', { class: 'text-base text-muted', text: 'No se pudo consultar la Agent Card en este momento.' }));
    }
    const cardUrl = `${a.url}/.well-known/agent-card.json`;
    const fields = { id: a.id, name: a.name, url: a.url, protocolVersion: a.protocolVersion, skills: a.skills, description: a.description, available: a.available, error: a.error };
    return el('section', { class: 'insp-card', 'aria-label': 'Agent Card del agente' },
      el('div', { class: 'insp-card-grid' },
        el('div', {}, el('p', { class: 'insp-sub', text: 'Nombre técnico' }), el('p', { class: 'font-mono text-lg font-bold', text: a.id }), el('p', { class: 'text-sm text-muted', text: a.name })),
        el('div', {}, el('p', { class: 'insp-sub', text: 'Endpoint A2A' }), el('p', { class: 'break-all font-mono text-base', text: a.url })),
        el('div', {}, el('p', { class: 'insp-sub', text: 'Protocolo' }), el('p', { class: 'text-lg font-bold', text: a.protocolVersion ? `A2A ${a.protocolVersion}` : 'no informado' })),
        el('div', {}, el('p', { class: 'insp-sub', text: 'Skills' }), el('p', { class: 'flex flex-wrap gap-1.5' }, (a.skills || []).length ? a.skills.map((s) => el('span', { class: 'chip chip-muted font-mono', text: s })) : 'ninguna informada'))),
      el('p', { class: 'flex flex-wrap items-center gap-2 text-sm' },
        el('span', { class: `chip ${a.available ? 'chip-ok' : 'chip-bad'}`, text: a.available ? 'Disponible ahora' : 'No disponible ahora' }),
        el('span', { class: 'text-muted', text: 'Consulta en vivo al agente. Tener una Agent Card no garantiza que el servicio esté activo.' })),
      disclose('card', [el('span', { text: 'Ver todos los campos y JSON' })],
        [el('dl', {}, idRow('Descripción', a.description), idRow('Agent Card original', cardUrl), idRow('Estado de la consulta', a.available ? 'disponible' : (a.error || 'sin respuesta'))),
          jsonBlock(fields, 'Campos de la Agent Card que expone app-core (/api/agents)'),
          el('p', { class: 'text-sm text-muted' }, 'El JSON original completo está en ', el('a', { href: cardUrl, target: '_blank', rel: 'noopener noreferrer', class: 'text-primary underline', text: cardUrl }), '; esta vista no lo copia para no alterarlo.')]));
  }

  // 7. Trazabilidad
  function trace(t) {
    const tk = t.task;
    const raw = t.events.map((e) => ({ id: e.id, type: e.type, at: e.at, agent: e.agent, correlationId: e.correlationId, message: e.message, payload: e.payload }));
    return disclose('trace', [el('strong', { text: 'Trazabilidad A2A' }), el('span', { class: 'insp-det-brief', text: 'identificadores, marcas de tiempo, eventos originales y errores técnicos' })],
      [el('dl', {}, idRow('Task id (A2A)', tk.a2aTaskId), idRow('Context id', tk.contextId), idRow('Correlation id', tk.correlationId), idRow('Task id (coordinador)', tk.id),
        idRow('Creada', fmtDateTime(tk.createdAt)), idRow('Última actualización', fmtDateTime(tk.updatedAt))),
      tk.error ? el('div', { class: 'insp-err' }, el('strong', { text: 'Error técnico' }), el('pre', { class: 'insp-json', tabindex: '0', text: tk.error })) : null,
      t.errors.length ? el('div', { class: 'insp-err' }, el('strong', { text: 'Eventos de error' }), el('pre', { class: 'insp-json', tabindex: '0', text: t.errors.join('\n') })) : null,
      disclose('events', [el('span', { text: `Eventos originales de esta tarea (${t.events.length})` })], [jsonBlock(raw, 'Eventos originales')])]);
  }

  // ------------------------------------------------------------------------------------------ pagina
  function detail(t) {
    const tk = t.task;
    const rv = ui.play && ui.play.taskId === tk.id ? replayView(ui.play.steps, ui.play.k) : null;
    return el('div', { class: 'insp-detail space-y-5' },
      el('div', { class: 'insp-head' },
        el('h3', { text: `${NAME(tk.agent)} · ${TASK_KIND[tk.kind] || tk.kind}${tk.round ? ` · ronda ${tk.round}` : ''}` })),
      el('section', { class: 'insp-block insp-hero', 'aria-label': 'Delegación A2A' }, sectionTitle(1, 'Delegación A2A', 'el coordinador envía la tarea al agente'), scene(t, rv), replayBar(t, rv)),
      el('section', { class: 'insp-block', 'aria-label': 'Ciclo de vida de la tarea' }, sectionTitle(2, 'Ciclo de vida de la tarea', 'estados A2A registrados'), lifecycle(t, rv)),
      el('section', { class: 'insp-block', 'aria-label': 'Resultado devuelto' }, sectionTitle(3, 'Resultado devuelto', `lo que ${NAME(tk.agent)} envía al coordinador`), result(t, rv)),
      el('section', { class: 'insp-block', 'aria-label': 'Herramientas y decisiones' }, sectionTitle(4, 'Herramientas Java y decisiones de Gemma'), tools(t, rv)),
      el('section', { class: 'space-y-3', 'aria-label': 'Detalle técnico del contrato A2A' },
        el('h3', { class: 'insp-more', text: 'Contrato y trazabilidad' }),
        params(t),
        el('div', { class: 'space-y-2' }, sectionTitle(6, 'Agent Card'), agentCard(tk.agent)),
        trace(t)));
  }

  function draw() {
    clear(view);
    if (ui.error && !ui.report) {
      view.append(stateBox('error', 'No se pudo cargar el inspector', ui.error, el('a', { href: '#/', class: 'btn btn-ghost mt-4' }, 'Volver al inicio')));
      return;
    }
    const r = ui.report;
    const runs = r.investigations || [];
    const everything = buildTraces(r.tasks, ui.events, ui.runId);
    const traces = everything.filter((t) => t.transport === 'A2A');       // el Inspector A2A solo muestra lo que cruzo el protocolo
    const internal = everything.length - traces.length;
    const sum = summarizeTraces(traces);
    if (!ui.taskId || !traces.some((t) => t.task.id === ui.taskId)) ui.taskId = traces.length ? traces[0].task.id : null;
    const current = traces.find((t) => t.task.id === ui.taskId) || null;
    const run = runs.find((x) => x.id === ui.runId);
    const investigationMs = run && run.startedAt && run.finishedAt ? new Date(run.finishedAt) - new Date(run.startedAt) : null;

    view.append(
      caseHeader(caseId, r.caseFile, 'a2a'),
      el('header', { class: 'insp-header' },
        el('div', {},
          el('h2', { text: 'Inspector A2A' }),
          el('p', { text: 'Observa cómo el coordinador delega tareas, cómo las procesan los agentes y qué resultados devuelven mediante A2A.' })),
        runs.length > 1 ? el('label', { class: 'text-sm font-semibold' }, 'Ejecución ',
          el('select', { class: 'input !w-auto !py-1.5', onchange: (e) => { stopPlay(false); ui.runId = e.target.value; ui.taskId = null; draw(); } },
            runs.map((x, i) => el('option', { value: x.id, selected: x.id === ui.runId || null, text: `Ejecución ${i + 1} · ${x.status}` })))) : null),
      metrics(sum, investigationMs),
      ...(internal ? [el('p', { class: 'insp-minis', role: 'note', text: `${internal} llamada${internal === 1 ? '' : 's'} interna${internal === 1 ? '' : 's'} de Rastro Core no se muestra${internal === 1 ? '' : 'n'} aquí: no cruzaron una frontera A2A.` })] : []),
      ...(ui.report.running ? [el('p', { class: 'text-sm font-semibold text-primary', role: 'status', text: 'Investigación en curso: la vista se actualiza sola.' })] : []));

    if (!traces.length) {
      view.append(stateBox('empty', 'Esta ejecución todavía no delegó tareas', 'Cuando el coordinador envíe la primera tarea A2A aparecerá aquí.'));
      return;
    }
    view.append(el('div', { class: 'insp-layout' }, el('aside', { class: 'insp-aside' }, ...taskPicker(traces)), current ? detail(current) : null));
  }

  view.append(el('div', { class: 'skeleton h-40 w-full', role: 'status', 'aria-label': 'Cargando' }));
  await load(true);
  return () => { clearTimeout(ui.timer); stopPlay(false); };
}
