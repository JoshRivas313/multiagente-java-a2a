import { currentTheme, onThemeChange } from './theme.js';

function cssColor(name, alpha) {
  const raw = getComputedStyle(document.documentElement).getPropertyValue(name).trim().split(/\s+/).join(',');
  return alpha === undefined ? `rgb(${raw})` : `rgba(${raw},${alpha})`;
}

// Un color por tipo de afirmacion (el relleno sigue reflejando el estado de verificacion).
const TYPE_COLORS = {
  URL: '37,99,235', SENDER: '13,148,136', ORGANIZATION: '99,102,241', OFFICIAL_ASSERTION: '147,51,234',
  URGENCY: '194,120,3', CREDENTIAL_REQUEST: '194,120,3', PAYMENT_REQUEST: '194,120,3',
};

function styleSheet() {
  const ink = cssColor('--c-ink');
  const typed = Object.entries(TYPE_COLORS).map(([t, c]) => ({ selector: `node[ctype = "${t}"]`, style: { 'border-color': `rgb(${c})`, 'border-width': 3 } }));
  return [
    { selector: 'node', style: { label: 'data(label)', color: ink, 'font-size': 11, 'text-wrap': 'wrap', 'text-max-width': 120, 'text-valign': 'bottom', 'text-margin-y': 6, 'border-width': 2, 'border-color': cssColor('--c-line'), 'background-color': cssColor('--c-surface2'), 'transition-property': 'opacity', 'transition-duration': '300ms' } },
    { selector: 'node[type = "evidence"]', style: { shape: 'round-rectangle', width: 50, height: 36, 'background-color': cssColor('--c-primary', 0.25), 'border-color': cssColor('--c-primary') } },
    { selector: 'node[type = "claim"]', style: { shape: 'ellipse', width: 30, height: 30, 'background-color': cssColor('--c-muted', 0.35), 'border-color': cssColor('--c-muted') } },
    { selector: 'node[type = "subject"]', style: { shape: 'diamond', width: 38, height: 38, 'background-color': cssColor('--c-surface'), 'border-color': cssColor('--c-primary'), 'font-weight': 'bold' } },
    ...typed,
    { selector: 'node[status = "CONFIRMED"]', style: { 'background-color': cssColor('--c-ok', 0.4) } },
    { selector: 'node[status = "REFUTED"]', style: { 'background-color': cssColor('--c-bad', 0.4) } },
    { selector: 'node[status = "SUSPICIOUS"]', style: { 'background-color': cssColor('--c-warn', 0.4) } },
    { selector: 'node:selected, node:active', style: { 'border-width': 5, 'border-color': cssColor('--c-primary') } },
    { selector: 'edge', style: { width: 1.5, 'curve-style': 'bezier', 'line-color': cssColor('--c-line'), 'target-arrow-color': cssColor('--c-line'), 'target-arrow-shape': 'triangle', 'arrow-scale': 0.8, 'transition-property': 'opacity', 'transition-duration': '300ms' } },
    { selector: 'edge[kind = "about"]', style: { 'line-style': 'dashed', 'line-color': cssColor('--c-primary', 0.6), 'target-arrow-color': cssColor('--c-primary', 0.6) } },
    { selector: 'edge[kind = "contradiction"]', style: { width: 3, 'line-style': 'dashed', 'line-color': cssColor('--c-bad'), 'target-arrow-color': cssColor('--c-bad'), 'source-arrow-color': cssColor('--c-bad'), 'source-arrow-shape': 'triangle', label: 'data(label)', color: cssColor('--c-bad'), 'font-size': 10, 'text-background-color': cssColor('--c-surface'), 'text-background-opacity': 1, 'text-background-padding': 2 } },
    { selector: '.dim', style: { opacity: 0.18 } },
    { selector: '.pending', style: { opacity: 0 } },
  ];
}

/**
 * Dibuja el grafo de evidencias con Cytoscape.js (servido localmente desde /vendor). Las relaciones son EXACTAMENTE las que
 * entrega el backend. opts: { onClaim(findingId), onSelect(nodeData), claimTypes: Map(findingId -> claimType) } o una funcion onClaim.
 */
export function renderGraph(container, graph, opts = {}) {
  const options = typeof opts === 'function' ? { onClaim: opts } : opts;
  if (!window.cytoscape) {
    container.textContent = 'No se pudo cargar Cytoscape.js (vendor/cytoscape.min.js).';
    return { destroy() {}, resize() {} };
  }
  const types = options.claimTypes || new Map();
  const reduce = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  const progressive = options.progressive !== false && !reduce;
  const elements = [
    ...graph.nodes.map((n) => ({ data: { id: n.id, label: n.label, type: n.type, status: n.status || '', risk: n.risk || '', findingId: n.findingId || '', ctype: types.get(n.findingId) || '' },
      classes: progressive ? 'pending' : '' })),
    ...graph.edges.map((e) => ({ data: { id: e.id, source: e.source, target: e.target, label: e.label, kind: e.kind }, classes: progressive ? 'pending' : '' })),
  ];
  const cy = window.cytoscape({ container, elements, style: styleSheet(), wheelSensitivity: 0.25, minZoom: 0.3, maxZoom: 1.6 });
  // Separacion suficiente y agrupacion por afinidad (los nodos conectados quedan cerca; los demas se repelen).
  const layout = cy.layout({ name: 'cose', animate: false, padding: 40, nodeRepulsion: () => 28000, idealEdgeLength: () => 80, nodeOverlap: 30, gravity: 1.2, numIter: 2000, componentSpacing: 40 });
  layout.run();
  cy.fit(undefined, 40);

  const timers = [];
  if (progressive) {
    // Aparicion progresiva de datos YA recibidos: evidencias, luego afirmaciones, luego sujetos, luego conexiones.
    const order = ['evidence', 'claim', 'subject'];
    let i = 0;
    order.forEach((t) => cy.nodes(`[type = "${t}"]`).forEach((n) => { timers.push(setTimeout(() => n.removeClass('pending'), 40 * i++)); }));
    cy.edges().forEach((e) => { timers.push(setTimeout(() => e.removeClass('pending'), 40 * i++ + 120)); });
  }

  cy.on('tap', 'node', (evt) => {
    const d = evt.target.data();
    const neighborhood = evt.target.closedNeighborhood();
    cy.elements().addClass('dim');
    neighborhood.removeClass('dim');
    if (options.onSelect) options.onSelect(d);
    if (d.type === 'claim' && d.findingId && options.onClaim) options.onClaim(d.findingId);
  });
  cy.on('tap', (evt) => {
    if (evt.target === cy) {
      cy.elements().removeClass('dim');
      if (options.onSelect) options.onSelect(null);
    }
  });
  const stop = onThemeChange(() => cy.style(styleSheet()));
  return {
    destroy() {
      stop();
      timers.forEach(clearTimeout);
      try { layout.stop(); } catch (e) { /* ya detenido */ }
      cy.destroy();
    },
    resize() { cy.resize(); },
    zoom(factor) { cy.zoom({ level: Math.min(1.6, Math.max(0.3, cy.zoom() * factor)), renderedPosition: { x: cy.width() / 2, y: cy.height() / 2 } }); },
    fit() { cy.fit(undefined, 40); },
    theme: currentTheme(),
  };
}
