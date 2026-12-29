// Escena A2A: tres personajes + coordinador. Todo el estado viene de deriveVisualState (eventos reales). La ruta A2A real es
// coordinador <-> agente: no se dibujan conexiones directas entre agentes.
import { A2A_HINT } from './glossary.js';
import { el, icon } from '../ui.js';
import { IDENTITY, STATE, character, characterState, displayName } from './agents.js';
import { lifecycle } from './components.js';
import { agentLine, edgeLabel, resultLine } from './narrative.js';

const REDUCED = typeof matchMedia === 'function' && matchMedia('(prefers-reduced-motion: reduce)').matches;
const animated = new Set(); // ids de eventos ya animados: un paquete A2A se anima una sola vez por evento real

/** Permite volver a animar los paquetes (repeticion de eventos ya registrados). */
export function resetAnimations() {
  animated.clear();
}

function stateChip(state) {
  const st = STATE[state];
  return el('span', { class: `chip ${st.chip} agent-chip` }, el('span', { 'aria-hidden': 'true', text: st.glyph }), st.label);
}

function agentNode(id, s, opts, lastEdge) {
  const state = characterState(s, id);
  const idn = IDENTITY[id];
  const sender = lastEdge && lastEdge.from === id;
  const summary = state === 'idle' ? '' : (state === 'done' || state === 'review' || state === 'error') ? resultLine(s, id) : agentLine(s, id);
  return el('button', { type: 'button', 'aria-pressed': String(opts.focus === id), 'data-agent': id, 'data-state': state, title: 'Ver detalle de este agente',
    class: `agent-node ${state === 'working' || state === 'receiving' ? 'agent-active' : ''} ${state === 'review' ? 'agent-review' : ''} ${state === 'done' ? 'agent-done' : ''} ${state === 'error' ? 'agent-failed' : ''} ${opts.focus === id ? 'agent-selected' : ''} ${sender ? 'agent-sender' : ''}`,
    onclick: () => opts.onFocus && opts.onFocus(id) },
    character(id, { state, size: 76 }),
    el('span', { class: 'agent-text' },
      el('span', { class: 'agent-name', text: displayName(id) }),
      el('span', { class: 'agent-role', text: idn.focus }),
      el('span', { class: 'flex flex-wrap items-center gap-2' }, stateChip(state)),
      lifecycle(s.agents[id]),
      summary ? el('span', { class: `agent-result ${state === 'done' || state === 'review' ? 'agent-result-done' : ''}`, 'aria-live': 'polite', text: summary }) : null));
}

/** Ultima comunicacion A2A de un agente con el coordinador. La solicitud de Argos sale de Argos; no llega directo a Nexo. */
function edgeFor(s, id) {
  return [...s.edges].reverse().find((e) => (e.kind === 'request' ? e.from === id : (e.to === id || e.from === id))) || null;
}

/**
 * Conector vertical agente <-> coordinador. Solo la comunicacion mas reciente del sistema se resalta (con flecha en su
 * sentido real y, una unica vez, un paquete que viaja); el resto queda en reposo.
 */
function link(id, s, latest) {
  const state = characterState(s, id);
  const live = state === 'working' || state === 'receiving';
  const edge = edgeFor(s, id);
  const active = Boolean(edge && latest && edge.id === latest.id && !s.finished);
  const play = active && !REDUCED && !animated.has(edge.id);
  if (play) animated.add(edge.id);
  const toAgent = edge && edge.from === 'coordinator';
  return el('div', { 'data-agent': id, 'data-dir': active ? (toAgent ? 'to-agent' : 'to-coord') : null,
    class: `a2a-link ${live ? 'a2a-link-live' : ''} ${active ? 'a2a-link-active' : ''} ${edge && edge.kind === 'request' && active ? 'a2a-link-warn' : ''}` },
    el('span', { class: 'a2a-line', 'aria-hidden': 'true' }),
    play ? el('span', { class: `a2a-packet ${toAgent ? 'packet-up' : 'packet-down'} ${edge.kind === 'request' ? 'packet-warn' : ''}`, 'aria-hidden': 'true' }) : null,
    active ? el('span', { class: 'a2a-edge-label', title: A2A_HINT, text: edgeLabel(edge) }) : null);
}

export function renderDiagram(s, opts = {}) {
  const lastEdge = s.edges.length ? s.edges[s.edges.length - 1] : null;
  const ids = Object.keys(IDENTITY);
  const activeId = lastEdge && !s.finished ? (lastEdge.from === 'coordinator' ? lastEdge.to : lastEdge.from) : null;
  const sending = Boolean(lastEdge && lastEdge.from === 'coordinator' && !s.finished);
  const bus = (cls, agent) => el('span', { class: `bus-seg ${cls} ${activeId === agent ? 'bus-live' : ''}`, 'aria-hidden': 'true' });
  return el('div', { class: `a2a-diagram ${opts.compact ? 'a2a-compact' : ''}`, role: 'group', 'aria-label': 'Agentes coordinados por Rastro Core' },
    el('div', { class: 'a2a-row' }, ids.map((id) => agentNode(id, s, opts, lastEdge))),
    el('div', { class: 'a2a-links' }, ids.map((id) => link(id, s, lastEdge))),
    el('div', { class: 'a2a-bus', 'aria-hidden': 'true' }, bus('bus-l', ids[0]), bus('bus-r', ids[2]), el('span', { class: `bus-drop ${activeId === ids[1] ? 'bus-live' : ''}` })),
    el('div', { class: `coordinator ${s.started && !s.finished ? 'coordinator-active' : ''} ${sending ? 'coordinator-sender' : ''}` },
      icon('radar', 'h-9 w-9 shrink-0 text-primary'),
      el('span', { class: 'flex flex-col' }, el('strong', { class: 'text-lg', text: 'Coordinador' }),
        el('span', { class: 'text-sm text-muted', text: Object.values(s.agents).some((a) => a.transport === 'LOCAL') ? 'Coordina el flujo: lo interno se llama en proceso y solo la auditoría se delega por A2A.' : 'Recibe resultados, coordina el flujo y delega tareas entre agentes.' }))));
}
