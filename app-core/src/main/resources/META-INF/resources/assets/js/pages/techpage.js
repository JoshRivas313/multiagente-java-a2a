// Detalles tecnicos: respaldo para preguntas. Secciones plegables que reutilizan los mismos componentes que las etapas.
// No abre su propio SSE: lee el reporte y los eventos que ya mantiene la pagina de la investigacion.
import { api } from '../api.js';
import { renderGraph } from '../graph.js';
import { el, clear, icon, stateBox, statusChip, riskChip, agentBadge, AGENTS, CLAIM_TYPES, fmtTime, fmtBytes } from '../ui.js';
import { agentPanel, a2aMessages, taskTable, reactSteps, EVENT_LABEL, AGENT_INFO } from '../visual/components.js';

const AGENT_IDS = ['visual-agent', 'investigator-agent', 'auditor-agent'];

export function createTechView({ caseId, getReport, getEvents, getState }) {
  const ui = { open: new Set(['agents']), agent: null, node: null, agentsInfo: null, graph: null, graphSig: null };
  const root = el('div', { class: 'space-y-3' });
  const sections = new Map();

  function section(key, title, count, build) {
    const body = el('div', { class: 'pt-3' });
    const det = el('details', { class: 'card !p-4', open: ui.open.has(key) || null },
      el('summary', { class: 'flex cursor-pointer items-center gap-2 text-base font-bold' }, title, count != null ? el('span', { class: 'chip chip-muted', text: String(count) }) : null), body);
    det.addEventListener('toggle', () => {
      if (det.open) ui.open.add(key); else ui.open.delete(key);
      if (key === 'graph' && det.open) drawGraph(false);
    });
    sections.set(key, { det, body, build });
    return det;
  }

  // ---- 1. Agent Cards, puertos y endpoints (movidos desde Inicio)
  function agentCards(body) {
    if (!ui.agentsInfo) { body.append(el('div', { class: 'skeleton h-16 w-full' })); loadAgentsInfo(); return; }
    body.append(el('div', { class: 'grid gap-3 md:grid-cols-3' }, ui.agentsInfo.map((a) => {
      const meta = AGENTS[a.id] || { icon: 'bolt' };
      return el('article', { class: 'rounded-xl border border-line p-3' },
        el('div', { class: 'flex items-center justify-between gap-2' }, el('span', { class: 'flex items-center gap-2 font-bold' }, icon(meta.icon, 'h-4 w-4 text-primary'), a.name),
          el('span', { class: `chip ${a.available ? 'chip-ok' : 'chip-bad'}`, text: a.available ? 'Disponible' : 'No disponible' })),
        el('p', { class: 'mt-2 text-sm text-muted', text: a.available ? a.description : (a.error || 'Sin respuesta') }),
        el('dl', { class: 'mt-2 space-y-1 text-xs' },
          el('div', {}, el('dt', { class: 'inline font-semibold', text: 'Agent Card: ' }), el('dd', { class: 'inline break-all font-mono text-muted', text: `${a.url}/.well-known/agent-card.json` })),
          el('div', {}, el('dt', { class: 'inline font-semibold', text: 'Endpoint A2A: ' }), el('dd', { class: 'inline break-all font-mono text-muted', text: a.url })),
          a.skills.length ? el('div', {}, el('dt', { class: 'inline font-semibold', text: 'Skills: ' }), el('dd', { class: 'inline font-mono text-muted', text: a.skills.join(', ') })) : null));
    })));
  }
  async function loadAgentsInfo() {
    try { ui.agentsInfo = await api.agents(); } catch (e) { ui.agentsInfo = []; }
    const s = sections.get('cards');
    if (s) { clear(s.body); s.build(s.body); }
  }

  // ---- 2. Agentes y ReAct (mismo componente que la etapa 3)
  function agents(body) {
    const vs = getState();
    const report = getReport();
    if (!ui.agent) ui.agent = AGENT_IDS.find((id) => vs.agents[id].status === 'working') || AGENT_IDS[1];
    body.append(el('div', { class: 'flex flex-wrap gap-2', role: 'group', 'aria-label': 'Agente' }, AGENT_IDS.map((id) => el('button', {
      type: 'button', 'aria-pressed': String(ui.agent === id), class: `btn ${ui.agent === id ? 'btn-primary' : 'btn-ghost'} !min-h-0 !px-3 !py-1.5`,
      onclick: () => { ui.agent = id; refreshSection('agents'); } }, icon(AGENT_INFO[id].icon, 'h-4 w-4'), AGENT_INFO[id].name))),
    el('div', { class: 'mt-3' }, agentPanel(vs, ui.agent, { tasks: report.tasks, detailed: true })));
  }

  // ---- 3. A2A, tareas, eventos
  const a2a = (body) => body.append(a2aMessages(getEvents()));
  const tasks = (body) => { const r = getReport(); body.append(r.tasks.length ? taskTable(r.tasks, { withAgent: true }) : stateBox('empty', 'Aún no hay tareas delegadas')); };
  function history(body) {
    const evs = getEvents().filter((e) => e.type !== 'HEARTBEAT');
    if (!evs.length) { body.append(stateBox('empty', 'Sin eventos todavía')); return; }
    body.append(el('ol', { class: 'max-h-[26rem] space-y-1 overflow-y-auto pr-1 text-sm', tabindex: '0', role: 'region', 'aria-label': 'Historial de eventos' }, evs.map((e) => el('li', { class: 'flex flex-wrap items-baseline gap-2 border-b border-line/60 py-1' },
      el('time', { class: 'font-mono text-xs text-muted', datetime: e.at, text: fmtTime(e.at) }), agentBadge(e.agent || 'coordinator'),
      el('span', { class: 'text-xs font-semibold uppercase tracking-wide text-muted', text: EVENT_LABEL[e.type] || e.type }), el('span', { class: 'min-w-0 break-words', text: e.message })))));
  }

  // ---- 4. hallazgos y evidencias
  function findings(body) {
    const r = getReport();
    if (!r.findings.length) { body.append(stateBox('empty', 'Sin hallazgos', 'Aparecerán cuando el investigador verifique las afirmaciones.')); return; }
    body.append(el('ul', { class: 'space-y-2' }, r.findings.map((f) => el('li', {}, el('a', { href: `#/case/${caseId}/finding/${f.id}`, class: 'block rounded-xl border border-line p-3 hover:bg-surface2' },
      el('div', { class: 'flex flex-wrap items-center gap-1.5' }, statusChip(f.status), riskChip(f.risk), el('span', { class: 'chip chip-muted', text: CLAIM_TYPES[f.claimType] || f.claimType })),
      el('p', { class: 'mt-1.5 break-words text-sm font-semibold', text: f.claim }), el('p', { class: 'text-xs text-muted', text: f.explanation }))))));
  }
  function evidences(body) {
    const r = getReport();
    body.append(el('ul', { class: 'space-y-2' }, r.evidences.map((e) => el('li', { class: 'flex flex-wrap items-center gap-3 rounded-xl border border-line p-2.5 text-sm' },
      el('a', { href: e.contentUrl, target: '_blank', rel: 'noopener', class: 'font-semibold text-primary underline', text: e.name }),
      el('span', { class: 'text-xs text-muted', text: `${e.kind} · ${fmtBytes(e.sizeBytes)} · sha256 ${e.sha256.slice(0, 12)}… · ${e.extractionStatus}` })))));
  }

  // ---- 5. grafo completo (zoom, desplazamiento, detalle de nodo)
  const canvas = el('div', { class: 'graph-canvas', role: 'img', 'aria-label': 'Grafo interactivo de evidencias, afirmaciones y sujetos verificados. La misma información está en Hallazgos.' });
  const detail = el('div', { class: 'rounded-xl border border-line p-3 text-sm', 'aria-live': 'polite' });
  function showNode() {
    clear(detail);
    const d = ui.node;
    if (!d) { detail.append(el('p', { class: 'text-muted', text: 'Selecciona un nodo para ver su detalle. Arrastra para desplazar; rueda o botones para acercar.' })); return; }
    const f = getReport().findings.find((x) => x.id === d.findingId);
    detail.append(el('p', { class: 'break-words font-bold', text: d.label }),
      el('p', { class: 'text-xs text-muted', text: d.type === 'evidence' ? 'Evidencia' : d.type === 'subject' ? 'Dominio / remitente / organización verificado' : `Afirmación · ${CLAIM_TYPES[f && f.claimType] || 'sin tipo'}` }),
      f ? el('div', { class: 'mt-2 space-y-1' }, el('div', { class: 'flex flex-wrap gap-1.5' }, statusChip(f.status), riskChip(f.risk)), el('p', { text: f.explanation }),
        el('a', { class: 'text-primary underline', href: `#/case/${caseId}/finding/${f.id}`, text: 'Ver hallazgo completo' })) : null);
  }
  function graphSection(body) {
    const r = getReport();
    if (!r.graph.nodes.length) { body.append(stateBox('empty', 'El grafo aparecerá con la primera evidencia analizada')); return; }
    const ctl = (label, fn, aria) => el('button', { type: 'button', class: 'btn btn-ghost !min-h-0 !px-3 !py-1', 'aria-label': aria, onclick: fn }, label);
    body.append(el('div', { class: 'mb-2 flex flex-wrap items-center gap-2' },
      ctl('+', () => ui.graph && ui.graph.zoom(1.3), 'Acercar'), ctl('−', () => ui.graph && ui.graph.zoom(1 / 1.3), 'Alejar'), ctl('Ajustar', () => ui.graph && ui.graph.fit(), 'Ajustar a la vista'),
      el('span', { class: 'ml-auto flex flex-wrap gap-1 text-xs' }, [['URL', 'chip-info'], ['Remitente', 'chip-muted'], ['Organización', 'chip-muted'], ['Aserción', 'chip-warn'], ['Contradicción', 'chip-bad']].map(([t, c]) => el('span', { class: `chip !py-0 ${c}`, text: t })))),
    canvas, el('div', { class: 'mt-2' }, detail));
    showNode();
  }
  /** Cytoscape necesita un contenedor visible y con tamano: se monta al abrir la seccion y solo se redibuja si cambian los datos. */
  function drawGraph(force) {
    const s = sections.get('graph');
    const r = getReport();
    if (!s || !s.det.open || !r.graph.nodes.length) return;
    const sig = JSON.stringify([r.graph.nodes.map((n) => [n.id, n.status]), r.graph.edges.map((e) => e.id)]);
    if (!force && ui.graph && ui.graphSig === sig) { setTimeout(() => ui.graph && ui.graph.resize(), 0); return; }
    setTimeout(() => {
      if (!canvas.isConnected || canvas.clientWidth === 0) return;
      if (ui.graph) { ui.graph.destroy(); ui.graph = null; }
      ui.graphSig = sig;
      try {
        const types = new Map(r.findings.map((f) => [f.id, f.claimType]));
        ui.graph = renderGraph(canvas, r.graph, { claimTypes: types, progressive: false, onSelect: (d) => { ui.node = d; showNode(); } });
      } catch (e) {
        console.warn('No se pudo dibujar el grafo', e);
        ui.graphSig = null;
      }
    }, 0);
  }

  function refreshSection(key) {
    const s = sections.get(key);
    if (s) { clear(s.body); s.build(s.body); }
  }

  let built = false;
  function build() {
    const r = getReport();
    const list = [
      ['agents', 'Agentes, ReAct y herramientas Java', null, agents],
      ['cards', 'Agent Cards, puertos y endpoints', null, agentCards],
      ['a2a', 'Mensajes A2A', null, a2a],
      ['tasks', 'Tareas A2A', r.tasks.length, tasks],
      ['events', 'Historial de eventos', getEvents().filter((e) => e.type !== 'HEARTBEAT').length, history],
      ['findings', 'Hallazgos', r.findings.length, findings],
      ['evidences', 'Evidencias', r.evidences.length, evidences],
      ['graph', 'Grafo de evidencias completo', null, graphSection],
    ];
    clear(root);
    list.forEach(([k, t, c, b]) => { root.append(section(k, t, c, b)); b(sections.get(k).body); });
    built = true;
  }

  return {
    el: root,
    /** Redibuja solo las secciones abiertas (las cerradas se reconstruyen al abrirse por la siguiente actualizacion). */
    update() {
      if (!getReport()) return;
      if (!built) { build(); drawGraph(false); return; }
      build();   // conserva las secciones abiertas (ui.open); el lienzo del grafo es un unico nodo reutilizado
      drawGraph(false);
    },
    destroy() { if (ui.graph) ui.graph.destroy(); ui.graph = null; },
    reactSteps,
  };
}
