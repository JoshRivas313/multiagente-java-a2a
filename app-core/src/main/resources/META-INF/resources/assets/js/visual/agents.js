// Identidad visual de los agentes (solo presentacion): los ids tecnicos, Agent Cards y contratos A2A no cambian.
// Un unico personaje SVG parametrizado por agente; el estado se expresa con data-state y lo anima el CSS.

export const IDENTITY = {
  'visual-agent': { name: 'LUMEN', short: 'Lumen', role: 'Agente visual', tagline: 'Observa', focus: 'Extracción y análisis de evidencias', blurb: 'Lee las evidencias y extrae enlaces, remitentes y afirmaciones.',
    traits: ['Rápido', 'Observador', 'Curioso'], quote: 'Veo un enlace… y piden claves. Eso no me gusta.',
    works: ['Lee imágenes, PDF o texto con Gemma multimodal.', 'Extrae enlaces, remitentes, organizaciones y señales de presión.', 'Java valida lo que extrajo antes de pasarlo al equipo.'],
    decides: 'Gemma lee la evidencia; Java valida la salida.' },
  'investigator-agent': { name: 'NEXO', short: 'Nexo', role: 'Agente investigador', tagline: 'Investiga', focus: 'Verificación de afirmaciones', blurb: 'Verifica dominios y remitentes mediante herramientas Java y fuentes autorizadas.',
    traits: ['Metódico', 'Analítico', 'Prudente'], quote: 'Voy a contrastar el dominio con el registro. Un momento.',
    works: ['inspect_domain: analiza el dominio de un enlace.', 'check_registry: contrasta con el registro de canales oficiales.', 'query_advisory: consulta alertas de seguridad (boletín CSIRT de demostración).'],
    decides: 'Gemma elige qué herramienta usar; Java la ejecuta y decide el estado de cada afirmación.' },
  'auditor-agent': { name: 'ARGOS', short: 'Argos', role: 'Agente auditor', tagline: 'Cuestiona', focus: 'Auditoría y evaluación', blurb: 'Revisa hallazgos, detecta contradicciones y solicita nuevas verificaciones.',
    traits: ['Escéptico', 'Riguroso', 'Crítico'], quote: 'No me convence que sea oficial. ¿Qué evidencia hay?',
    works: ['check_contradictions: busca afirmaciones que se contradicen.', 'check_source_coverage: revisa si hay fuentes suficientes.', 'request_verification: pide nuevas verificaciones al coordinador.'],
    decides: 'Gemma propone qué revisar; Java aplica las reglas y decide el veredicto.' },
};

export const STATE = {
  idle: { label: 'Disponible', chip: 'chip-muted', glyph: '○' },
  receiving: { label: 'Tarea recibida', chip: 'chip-info', glyph: '➜' },
  working: { label: 'Trabajando', chip: 'chip-info', glyph: '●' },
  done: { label: 'Completado', chip: 'chip-ok', glyph: '✓' },
  review: { label: 'Requiere revisión', chip: 'chip-warn', glyph: '⚠' },
  error: { label: 'Error', chip: 'chip-bad', glyph: '✕' },
  unavailable: { label: 'No disponible', chip: 'chip-bad', glyph: '–' },
};

/** Estado visual de un agente, derivado solo del estado visual (que a su vez sale de eventos reales). */
export function characterState(vs, id) {
  const a = vs.agents[id];
  if (a.status === 'failed') return 'error';
  if (a.status === 'delegated') return 'receiving';
  if (a.status === 'working') return 'working';
  if (a.status === 'done') {
    const r = id === 'auditor-agent' && a.round != null ? vs.rounds.get(a.round) : null;
    return r && r.requestedMore ? 'review' : 'done';
  }
  return 'idle';
}

const NS = 'http://www.w3.org/2000/svg';
function s(tag, attrs = {}, ...kids) {
  const n = document.createElementNS(NS, tag);
  Object.entries(attrs).forEach(([k, v]) => n.setAttribute(k, v));
  kids.forEach((c) => c && n.append(c));
  return n;
}

const PLATE = '#0b1220';
const LIGHT = { 'visual-agent': '#bfdbfe', 'investigator-agent': '#99f6e4', 'auditor-agent': '#ddd6fe' };

function face(id) {
  const light = LIGHT[id];
  if (id === 'visual-agent') {
    return [s('rect', { x: 36, y: 44, width: 48, height: 14, rx: 7, fill: light, opacity: 0.9, class: 'char-visor' }),
      s('svg', { x: 36, y: 44, width: 48, height: 14, overflow: 'hidden' }, s('rect', { class: 'char-beam', x: -12, y: 0, width: 12, height: 14, fill: '#fff', opacity: 0.9 }))];
  }
  if (id === 'investigator-agent') {
    return [s('circle', { cx: 47, cy: 51, r: 6.5, fill: light, class: 'char-eye' }), s('circle', { cx: 73, cy: 51, r: 6.5, fill: light, class: 'char-eye' }),
      s('circle', { cx: 47, cy: 51, r: 2.4, fill: PLATE }), s('circle', { cx: 73, cy: 51, r: 2.4, fill: PLATE })];
  }
  return [s('path', { d: 'M37 41 L55 44 M83 41 L65 44', stroke: light, 'stroke-width': 3, 'stroke-linecap': 'round', fill: 'none', class: 'char-brow' }),
    s('rect', { x: 37, y: 48, width: 46, height: 9, rx: 4.5, fill: light, class: 'char-eye' }), s('circle', { cx: 60, cy: 52.5, r: 2.6, fill: PLATE })];
}

function emblem(id) {
  const light = LIGHT[id];
  if (id === 'visual-agent') return s('g', { class: 'char-emblem' }, s('ellipse', { cx: 60, cy: 96, rx: 8, ry: 5, fill: 'none', stroke: light, 'stroke-width': 2 }), s('circle', { cx: 60, cy: 96, r: 2.4, fill: light }));
  if (id === 'investigator-agent') return s('g', { class: 'char-emblem' }, s('circle', { cx: 58, cy: 94, r: 5, fill: 'none', stroke: light, 'stroke-width': 2 }), s('path', { d: 'M62 98 L67 103', stroke: light, 'stroke-width': 2.4, 'stroke-linecap': 'round' }));
  return s('g', { class: 'char-emblem' }, s('path', { d: 'M60 87 L69 90 V97 C69 103 65 106 60 108 C55 106 51 103 51 97 V90 Z', fill: 'none', stroke: light, 'stroke-width': 2, 'stroke-linejoin': 'round' }), s('path', { d: 'M56 97 L59 100 L65 93', fill: 'none', stroke: light, 'stroke-width': 2, 'stroke-linecap': 'round', 'stroke-linejoin': 'round' }));
}

function badge() {
  return s('g', { class: 'char-badge', transform: 'translate(98 104)' }, s('circle', { r: 12, class: 'badge-bg' }),
    s('path', { class: 'badge-ok', d: 'M-5 0 L-1.5 3.5 L5 -3.5', fill: 'none', stroke: '#fff', 'stroke-width': 2.6, 'stroke-linecap': 'round', 'stroke-linejoin': 'round' }),
    s('path', { class: 'badge-warn', d: 'M0 -5.5 V1.5 M0 5.2 V5.3', fill: 'none', stroke: '#fff', 'stroke-width': 2.8, 'stroke-linecap': 'round' }),
    s('path', { class: 'badge-bad', d: 'M-4 -4 L4 4 M4 -4 L-4 4', fill: 'none', stroke: '#fff', 'stroke-width': 2.6, 'stroke-linecap': 'round' }));
}

/** Personaje del agente. `state`: idle|receiving|working|done|review|error|unavailable. Decorativo: el texto de estado va aparte. */
export function character(id, { state = 'idle', size = 96 } = {}) {
  const idn = IDENTITY[id];
  const radar = id === 'investigator-agent'
    ? s('g', { class: 'char-radar', transform: 'translate(95 24)' }, s('circle', { r: 11, fill: 'none', stroke: 'rgb(var(--ag))', 'stroke-width': 2, opacity: 0.55 }),
      s('circle', { r: 5, fill: 'none', stroke: 'rgb(var(--ag))', 'stroke-width': 1.5, opacity: 0.55 }), s('path', { class: 'char-sweep', d: 'M0 0 L11 0', stroke: 'rgb(var(--ag))', 'stroke-width': 2.5, 'stroke-linecap': 'round' }))
    : null;
  const svg = s('svg', { viewBox: '0 0 120 124', width: size, height: size * 124 / 120, 'aria-hidden': 'true', focusable: 'false', class: 'char-svg' },
    s('circle', { cx: 60, cy: 66, r: 54, class: 'char-ring', fill: 'none', 'stroke-width': 3 }),
    s('g', { class: 'char-body' },
      s('line', { x1: 60, y1: 12, x2: 60, y2: 26, stroke: 'rgb(var(--ag))', 'stroke-width': 3, 'stroke-linecap': 'round' }), s('circle', { cx: 60, cy: 10, r: 4.5, class: 'char-tip' }),
      s('rect', { x: 20, y: 90, width: 14, height: 18, rx: 7, class: 'char-arm' }), s('rect', { x: 86, y: 90, width: 14, height: 18, rx: 7, class: 'char-arm' }),
      s('rect', { x: 36, y: 80, width: 48, height: 34, rx: 12, class: 'char-fill' }), s('rect', { x: 46, y: 86, width: 28, height: 22, rx: 8, fill: PLATE }), emblem(id),
      s('rect', { x: 24, y: 26, width: 72, height: 50, rx: 18, class: 'char-fill' }), s('rect', { x: 31, y: 33, width: 58, height: 36, rx: 12, fill: PLATE }), ...face(id),
      radar, badge()));
  return el0('span', { class: 'char', 'data-agent': id, 'data-state': state, role: 'img', 'aria-label': `${idn.name}, ${idn.role}: ${STATE[state].label}`, style: `--char:${size}px` }, svg);
}

function el0(tag, attrs, child) {
  const n = document.createElement(tag);
  Object.entries(attrs).forEach(([k, v]) => n.setAttribute(k, v));
  n.append(child);
  return n;
}
