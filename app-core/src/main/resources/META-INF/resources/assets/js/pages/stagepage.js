// Investigacion por etapas. Todo el estado sale de eventos reales (SSE + historial) a traves de visual/model.js;
// refrescar la pagina reconstruye la misma vista desde el backend. "Estado real" (rs) y "vista seleccionada" (vs/stage) se
// mantienen separados: revisar una etapa anterior o repetir la animacion nunca altera el resultado real.
import { api } from '../api.js';
import { el, clear, toast, stateBox, CASE_STATUS } from '../ui.js';
import { resetAnimations } from '../visual/diagram.js';
import { deriveVisualState, latestRunEvents, STAGES, failedStage } from '../visual/model.js';
import { createStages } from './stages.js';
import { createTechView } from './techpage.js';

const RELOAD_ON = new Set(['INVESTIGATION_STARTED', 'TASK_CREATED', 'PARTIAL_RESULT', 'FINDING', 'CONTRADICTION', 'AUDIT_COMPLETED', 'INVESTIGATION_COMPLETED', 'ERROR']);

export async function renderStagePage(root, caseId) {
  const st = {
    events: [], seen: new Set(), report: null, selected: null, replay: null, tech: false, showForm: false,
    focusAgent: null, revealed: new Set(), shownStage: null, diagramSig: null, diagramEl: null, es: null, timers: {}, stage1: null, pending: false,
  };

  const topbar = el('header', { class: 'topbar' });
  const viewbar = el('div', { class: 'viewbar hidden', role: 'status' });
  const body = el('section', { class: 'stage-body', 'aria-label': 'Etapa de la investigación' });
  const techRoot = el('div', { class: 'hidden' });
  const shell = el('div', { class: 'stage-shell' }, topbar, viewbar, body, techRoot);
  root.append(shell);

  const realState = () => deriveVisualState(st.events);
  const viewState = () => (st.replay ? deriveVisualState(st.events, st.replay.upTo) : realState());
  const displayedStage = (rs, vs) => st.selected ?? (st.replay ? vs.followStage : rs.followStage);

  const stages = createStages({ st, caseId, loadReport: () => loadReport(), render: () => render(), startInvestigation: (b) => startInvestigation(b) });
  const tech = createTechView({ caseId, getReport: () => st.report, getEvents: () => st.events, getState: realState });
  techRoot.append(tech.el);

  // ------------------------------------------------------------ datos
  async function loadReport() {
    try {
      st.report = await api.caseReport(caseId);
      render();
    } catch (e) {
      clear(body).append(stateBox('error', 'No se pudo cargar la investigación', e.message, el('a', { href: '#/', class: 'btn btn-ghost mt-4' }, 'Volver al inicio')));
    }
  }

  function schedule(fn, key, ms) {
    clearTimeout(st.timers[key]);
    st.timers[key] = setTimeout(fn, ms);
  }

  function onEvent(ev) {
    if (ev.type === 'HEARTBEAT') return;
    if (ev.id != null) {
      if (st.seen.has(ev.id)) return;
      st.seen.add(ev.id);
    }
    st.events.push(ev);
    if (ev.type === 'INVESTIGATION_STARTED') st.pending = false;
    if (!st.replay) schedule(render, 'render', 80);
    if (RELOAD_ON.has(ev.type)) schedule(loadReport, 'report', 350);
  }

  async function connect() {
    const es = new EventSource(api.eventsUrl(caseId));
    st.es = es;
    es.onmessage = (m) => { try { onEvent(JSON.parse(m.data)); } catch (e) { /* evento malformado */ } };
    try { (await api.history(caseId)).forEach(onEvent); } catch (e) { /* el historial es complementario */ }
    render();
  }

  // ------------------------------------------------------------ acciones
  async function startInvestigation(btn) {
    btn.disabled = true;
    st.pending = true;
    try {
      await api.startInvestigation(caseId);
      st.selected = null;
      st.showForm = false;
      render();
    } catch (e) {
      st.pending = false;
      toast(e.message, 'error');
      btn.disabled = false;
    }
  }

  /** Ritmo de la repeticion: mas tiempo tras un mensaje A2A (para ver el paquete viajar) y menos entre pasos de herramientas. */
  const REPLAY_MS = { A2A_DELEGATION: 1300, REINVESTIGATION_REQUESTED: 1400, AUDIT_COMPLETED: 900, CONTRADICTION: 900, PARTIAL_RESULT: 800, TOOL_CALL: 320, FINDING: 380, TASK_UPDATE: 420 };

  /** Repite la animacion con los eventos ya registrados: no vuelve a llamar a los agentes ni al modelo. Un unico temporizador encadenado. */
  function startReplay() {
    const run = latestRunEvents(st.events);
    if (!run.length) return;
    clearTimeout(st.timers.replay);
    resetAnimations();
    st.revealed.clear();
    st.diagramSig = null;
    st.selected = null;
    let k = 0;
    st.replay = { upTo: run[0].id, k: 0, total: run.length };
    const tick = () => {
      k += 1;
      if (k >= run.length) { stopReplay(); return; }
      st.replay.upTo = run[k].id;
      st.replay.k = k;
      render();
      st.timers.replay = setTimeout(tick, REPLAY_MS[run[k].type] || 450);
    };
    render();
    st.timers.replay = setTimeout(tick, REPLAY_MS[run[0].type] || 450);
  }

  function stopReplay() {
    clearTimeout(st.timers.replay);
    st.replay = null;
    st.diagramSig = null;
    st.selected = null;
    render();
  }

  function toggleTech() {
    st.tech = !st.tech;
    body.classList.toggle('hidden', st.tech);
    techRoot.classList.toggle('hidden', !st.tech);
    render();
  }

  // ------------------------------------------------------------ render
  function render() {
    if (!st.report) { clear(topbar).append(el('div', { class: 'skeleton h-8 w-full' })); return; }
    const rs = realState();
    const vs = viewState();
    const stage = displayedStage(rs, vs);
    shell.dataset.mode = st.replay ? 'replay' : 'live';
    shell.dataset.stage = String(stage);
    renderTopbar(st.replay ? vs : rs, stage);
    if (st.tech) {
      viewbar.classList.add('hidden');
      schedule(() => tech.update(), 'tech', 250);
      return;
    }
    renderViewbar(rs, stage);
    const changed = st.shownStage !== stage;
    st.shownStage = stage;
    clear(body).append(stages.render(stage, vs, rs));
    body.querySelectorAll('.chat-feed').forEach((f) => { f.scrollTop = f.scrollHeight; });
    if (changed && !st.replay) { body.style.animation = 'none'; void body.offsetWidth; body.style.animation = ''; }
  }

  function stepState(n, rs) {
    const bad = rs.finished ? failedStage(rs) : null;       // una ejecucion con error no se muestra como completada
    if (bad) return n < bad ? 'completed' : n === bad ? 'error' : n === 4 ? 'completed' : 'pending';
    if (n > 1 && n > rs.realStage) return 'pending';
    if (rs.finished || n < rs.followStage) return 'completed';
    return 'active';
  }
  const STATE_LABEL = { pending: 'pendiente', active: 'en curso', completed: 'completada', error: 'con error' };

  function renderTopbar(rs, stage) {
    const c = st.report.caseFile;
    const cs = st.replay ? { cls: 'chip-warn', label: 'Reproducción' } : (CASE_STATUS[c.status] || CASE_STATUS.OPEN);
    const steps = STAGES.map((s) => {
      const state = stepState(s.n, rs);
      const live = state === 'active' && s.n === rs.followStage && rs.started && !rs.finished;
      return el('button', { type: 'button', class: 'step', 'data-state': state, 'data-live': String(live), disabled: state === 'pending',
        'aria-current': !st.tech && s.n === stage ? 'step' : null, 'aria-label': `Etapa ${s.n}: ${s.label}, ${STATE_LABEL[state]}`,
        onclick: () => { if (st.tech) toggleTech(); if (st.replay) stopReplay(); st.selected = s.n; render(); } },
        el('span', { class: 'step-dot', 'aria-hidden': 'true', text: state === 'completed' ? '✓' : state === 'error' ? '!' : String(s.n) }),
        el('span', { text: s.label }));
    });
    clear(topbar).append(
      el('a', { href: '#/', class: 'text-sm font-semibold text-muted hover:text-ink', 'aria-label': 'Volver al inicio' }, '←'),
      el('div', { class: 'min-w-0 max-w-[16rem]' }, el('p', { class: 'truncate text-sm font-bold', title: c.title, text: c.title }), el('span', { class: `chip ${cs.cls}`, text: cs.label })),
      el('nav', { class: 'stepper', 'aria-label': 'Etapas de la investigación' }, steps),
      el('div', { class: 'flex flex-wrap items-center gap-2' },
        el('button', { type: 'button', class: 'btn btn-ghost !px-3 !py-1.5 !min-h-0', 'aria-pressed': String(st.tech), onclick: toggleTech },
          st.tech ? 'Volver a las etapas' : 'Detalles técnicos'),
        el('a', { href: `#/case/${caseId}/a2a`, class: 'btn btn-ghost !px-3 !py-1.5 !min-h-0' }, 'Inspector A2A'),
        el('a', { href: `#/case/${caseId}/compare`, class: 'btn btn-ghost !px-3 !py-1.5 !min-h-0' }, 'Comparar'),
        ));
  }

  function renderViewbar(rs, stage) {
    const real = STAGES[Math.min(rs.followStage, 4) - 1].label;
    const differs = st.selected != null && st.selected !== rs.followStage;
    const show = differs || st.replay || rs.started;
    viewbar.classList.toggle('hidden', !show);
    viewbar.dataset.mode = st.replay ? 'replay' : 'live';
    if (!show) return;
    const btn = (label, fn, extra = {}) => el('button', { type: 'button', class: 'btn btn-ghost !min-h-0 !px-3 !py-1', onclick: fn, ...extra }, label);
    const label = STAGES[stage - 1].label;
    const left = st.replay
      ? [el('span', { class: 'chip chip-warn', text: 'Reproducción histórica' }), el('span', { class: 'text-sm', text: `evento ${st.replay.k + 1} de ${st.replay.total} · sin volver a ejecutar a los agentes` })]
      : rs.finished
        ? [el('span', { class: 'chip chip-ok', text: '✓ Investigación completada' }), differs ? el('span', { class: 'text-sm', text: `· Estás revisando ${label}` }) : null]
        : differs ? [el('span', { class: 'chip chip-info' }, el('span', { class: 'live-dot mr-1 inline-block h-2 w-2 rounded-full bg-current', 'aria-hidden': 'true' }), `En vivo: ${real}`), el('span', { class: 'text-sm', text: `· Estás revisando ${label}` })]
          : [el('span', { class: 'chip chip-info' }, el('span', { class: 'live-dot mr-1 inline-block h-2 w-2 rounded-full bg-current', 'aria-hidden': 'true' }), `En vivo: ${real}`)];
    clear(viewbar).append(el('span', { class: 'flex flex-wrap items-center gap-2' }, left),
      el('span', { class: 'flex flex-wrap gap-2' },
        st.replay || differs ? btn('Seguir en vivo', () => { if (st.replay) stopReplay(); else { st.selected = null; render(); } }) : null,
        !st.replay ? btn('Repetir animación', startReplay, { disabled: !rs.started, title: 'Repite solo la animación con los eventos ya registrados; no vuelve a llamar al modelo' }) : null));
  }

  // El contador "Ahora" solo cambia su texto cada segundo; no vuelve a dibujar la etapa.
  const tick = setInterval(() => {
    document.querySelectorAll('.live-timer[data-live="1"]').forEach((t) => {
      const sec = Math.max(0, Math.round((Date.now() - Number(t.dataset.start)) / 1000));
      t.textContent = `⏱ ${sec < 60 ? `${sec} s` : `${Math.floor(sec / 60)} min ${String(sec % 60).padStart(2, '0')} s`}`;
    });
  }, 1000);

  // ------------------------------------------------------------ arranque / limpieza
  render();
  await loadReport();
  await connect();

  return () => {
    clearInterval(tick);
    Object.values(st.timers).forEach(clearTimeout);
    if (st.es) st.es.close();
    tech.destroy();
  };
}
