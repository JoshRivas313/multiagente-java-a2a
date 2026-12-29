// Investigacion por etapas. Todo el estado sale de eventos reales (SSE + historial) a traves de visual/model.js;
// refrescar la pagina reconstruye la misma vista desde el backend. "Estado real" (rs) y "vista seleccionada" (vs/stage) se
// mantienen separados: revisar una etapa anterior o repetir la animacion nunca altera el resultado real.
import { api } from '../api.js';
import { el, clear, toast, stateBox } from '../ui.js';
import { resetAnimations } from '../visual/diagram.js';
import { deriveVisualState, latestRunEvents, STAGES, failedStage } from '../visual/model.js';
import { createStages } from './stages.js';
import { caseBarParts } from './casenav.js';
import { deriveHud, toolLabel, RISK_LABEL, RISK_FILL } from '../visual/hud.js';

const RELOAD_ON = new Set(['INVESTIGATION_STARTED', 'TASK_CREATED', 'PARTIAL_RESULT', 'FINDING', 'CONTRADICTION', 'AUDIT_COMPLETED', 'INVESTIGATION_COMPLETED', 'ERROR']);

const STAGE_KEY = (caseId) => `rastro.stage.${caseId}`;
function savedStage(caseId) {
  try { const v = Number(sessionStorage.getItem(STAGE_KEY(caseId))); return v >= 1 && v <= 4 ? v : null; } catch (e) { return null; }
}
function saveStage(caseId, n) {
  try { if (n == null) sessionStorage.removeItem(STAGE_KEY(caseId)); else sessionStorage.setItem(STAGE_KEY(caseId), String(n)); } catch (e) { /* sin almacenamiento */ }
}

export async function renderStagePage(root, caseId) {
  const st = {
    events: [], seen: new Set(), report: null, selected: savedStage(caseId), replay: null, showForm: false,
    focusAgent: null, revealed: new Set(), shownStage: null, diagramSig: null, diagramEl: null, es: null, timers: {}, stage1: null, pending: false,
  };

  const topbar = el('header', { class: 'case-bar' });
  const viewbar = el('div', { class: 'viewbar hidden', role: 'status' });
  const body = el('section', { class: 'stage-body', 'aria-label': 'Etapa de la investigación' });
  const hud = el('div', { class: 'hud', role: 'status', 'aria-label': 'Estado del caso' });
  const shell = el('div', { class: 'stage-shell' }, topbar, viewbar, body, hud);
  root.append(shell);

  const realState = () => deriveVisualState(st.events);
  const viewState = () => (st.replay ? deriveVisualState(st.events, st.replay.upTo) : realState());
  // Una etapa elegida (o guardada) que todavia no existe -p. ej. los eventos aun no cargaron- no se descarta: solo se sigue la etapa real hasta que exista.
  const displayedStage = (rs, vs) => (st.selected != null && stepState(st.selected, rs) !== 'pending' ? st.selected : (st.replay ? vs.followStage : rs.followStage));

  const stages = createStages({ st, caseId, loadReport: () => loadReport(), render: () => render(), startInvestigation: (b) => startInvestigation(b) });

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
  function scheduleTick() {
    clearTimeout(st.timers.replay);
    const r = st.replay;
    if (!r || r.paused) return;
    st.timers.replay = setTimeout(advance, REPLAY_MS[r.run[r.k].type] || 450);
  }

  function seek(k) {
    const r = st.replay;
    if (!r) return;
    r.k = Math.max(0, Math.min(r.run.length - 1, k));
    r.upTo = r.run[r.k].id;
    render();
  }

  function advance() {
    const r = st.replay;
    if (!r) return;
    if (r.k + 1 >= r.run.length) { stopReplay(); return; }
    seek(r.k + 1);
    scheduleTick();
  }

  function setPaused(paused) {
    if (!st.replay) return;
    st.replay.paused = paused;
    if (paused) clearTimeout(st.timers.replay); else scheduleTick();
    render();
  }

  function startReplay() {
    const run = latestRunEvents(st.events);
    if (!run.length) return;
    clearTimeout(st.timers.replay);
    resetAnimations();
    st.revealed.clear();
    st.diagramSig = null;
    st.selected = null;
    st.replay = { run, upTo: run[0].id, k: 0, total: run.length, paused: false };
    render();
    scheduleTick();
  }

  function stopReplay() {
    clearTimeout(st.timers.replay);
    st.replay = null;
    replayUi = null;
    viewbar.dataset.ui = '';
    st.diagramSig = null;
    st.selected = null;
    render();
  }

  // ------------------------------------------------------------ render
  function render() {
    if (!st.report) { clear(topbar).append(el('div', { class: 'skeleton h-8 w-full' })); return; }
    const rs = realState();
    saveStage(caseId, st.selected);
    const vs = viewState();
    const stage = displayedStage(rs, vs);
    shell.dataset.mode = st.replay ? 'replay' : 'live';
    shell.dataset.stage = String(stage);
    renderTopbar(st.replay ? vs : rs, stage);
    renderViewbar(rs, stage);
    renderHud(st.replay ? st.replay.upTo : Infinity);
    const changed = st.shownStage !== stage;
    st.shownStage = stage;
    clear(body).append(stages.render(stage, vs, rs));
    body.querySelectorAll('.chat-feed, .ledger-feed, .console-feed').forEach((f) => { f.scrollTop = f.scrollHeight; });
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
    const steps = STAGES.map((s) => {
      const state = stepState(s.n, rs);
      const live = state === 'active' && s.n === rs.followStage && rs.started && !rs.finished;
      return el('button', { type: 'button', class: 'step', 'data-state': state, 'data-live': String(live), disabled: state === 'pending',
        'aria-current': s.n === stage ? 'step' : null, 'aria-label': `Etapa ${s.n}: ${s.label}, ${STATE_LABEL[state]}`,
        onclick: () => { if (st.replay) stopReplay(); st.selected = s.n; render(); } },
        el('span', { class: 'step-dot', 'aria-hidden': 'true', text: state === 'completed' ? '✓' : state === 'error' ? '!' : String(s.n) }),
        el('span', { text: s.label }));
    });
    // El estado del caso es el real; la reproduccion se senala en la barra de vista, no aqui.
    clear(topbar).append(...caseBarParts(caseId, st.report.caseFile, 'journey', el('nav', { class: 'stepper', 'aria-label': 'Etapas del recorrido' }, steps)));
  }

  let replayUi = null;

  // ------------------------------------------------------------ HUD (solo eventos reales)
  const stat = (label, value, cls = '') => el('div', { class: `hud-stat ${cls}` }, el('span', { class: 'hud-label', text: label }), el('span', { class: 'hud-value', text: String(value) }));

  function riskMeter(risk) {
    const fill = RISK_FILL[risk] || 0;
    const cells = [1, 2, 3].map((n) => el('span', { class: 'hud-cell', 'data-on': String(n <= fill), 'aria-hidden': 'true' }));
    return el('div', { class: 'hud-stat', 'data-risk': risk }, el('span', { class: 'hud-label', text: 'Riesgo' }),
      el('span', { class: 'hud-risk' }, el('span', { class: 'hud-cells' }, ...cells), el('span', { class: 'hud-value', text: RISK_LABEL[risk] || risk })));
  }

  function renderHud(upTo) {
    const h = deriveHud(st.events, upTo);
    hud.classList.toggle('hidden', !h.started);
    if (!h.started) { clear(hud); return; }
    const lastText = h.last ? `${toolLabel(h.last.tool)} · ${h.last.origin === 'GUARD' ? 'Java' : 'Gemma'}${h.last.success ? '' : ' · repetida, rechazada'}` : 'Esperando el primer paso';
    clear(hud).append(riskMeter(h.risk),
      stat('Ronda', h.rounds || '—'),
      stat('Pasos', `${h.steps}`),
      stat('Gemma pidió', h.model, 'hud-model'),
      stat('Java completó', h.guard, 'hud-guard'),
      stat('Rechazados', h.rejected, h.rejected ? 'hud-bad' : ''),
      el('div', { class: 'hud-last' }, el('span', { class: 'hud-label', text: 'Último paso' }), el('span', { class: 'hud-value', text: lastText })));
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
    if (st.replay) {
      const r = st.replay;
      const text = `evento ${r.k + 1} de ${r.total} · sin volver a ejecutar a los agentes`;
      if (replayUi && viewbar.dataset.ui === 'replay') {          // actualizar en el sitio para no cortar el arrastre del control
        replayUi.label.textContent = text;
        replayUi.slider.max = String(r.total - 1);
        replayUi.slider.value = String(r.k);
        replayUi.pause.textContent = r.paused ? 'Continuar' : 'Pausar';
        replayUi.pause.setAttribute('aria-pressed', String(r.paused));
        return;
      }
      const label = el('span', { class: 'text-sm', text });
      const slider = el('input', { type: 'range', min: '0', max: String(r.total - 1), value: String(r.k), class: 'replay-slider', 'aria-label': 'Ir a un evento de la repetición',
        oninput: (e) => { const k = Number(e.target.value); setPaused(true); seek(k); } });   // leer antes: pausar re-renderiza y devuelve el control al valor anterior
      const pause = btn(r.paused ? 'Continuar' : 'Pausar', () => setPaused(!st.replay.paused), { 'aria-pressed': String(r.paused), title: 'Pausa o continúa la repetición' });
      replayUi = { label, slider, pause };
      viewbar.dataset.ui = 'replay';
      clear(viewbar).append(el('span', { class: 'flex flex-wrap items-center gap-2' }, el('span', { class: 'chip chip-warn', text: 'Reproducción histórica' }), label),
        el('span', { class: 'replay-controls' }, slider, pause, btn('Seguir en vivo', () => stopReplay())));
      return;
    }
    viewbar.dataset.ui = '';
    const left = rs.finished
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
  };
}
