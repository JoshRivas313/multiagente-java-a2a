// Utilidades de interfaz. Todo el contenido dinámico se inserta con textContent (nunca innerHTML)
// porque evidencias, URLs y respuestas de agentes son contenido no confiable.

const SVG_NS = 'http://www.w3.org/2000/svg';

const ICONS = {
  eye: '<path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/>',
  search: '<circle cx="11" cy="11" r="7"/><path d="m21 21-4.3-4.3"/>',
  shield: '<path d="M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z"/><path d="m9 12 2 2 4-4"/>',
  sun: '<circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/>',
  doom: '<circle cx="12" cy="12" r="8"/><path d="M12 2v5M12 17v5M2 12h5M17 12h5"/><circle cx="12" cy="12" r="1.5"/>',
  moon: '<path d="M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8z"/>',
  upload: '<path d="M12 16V4m0 0-4 4m4-4 4 4"/><path d="M4 16v3a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-3"/>',
  radar: '<circle cx="12" cy="12" r="8"/><circle cx="12" cy="12" r="2.5"/><path d="M12 2v4M12 18v4M2 12h4M18 12h4"/>',
  check: '<path d="m5 12 4.5 4.5L19 7"/>',
  cross: '<path d="M6 6l12 12M18 6 6 18"/>',
  alert: '<path d="M12 4 2.5 20h19z"/><path d="M12 10v4M12 17.5v.01"/>',
  help: '<circle cx="12" cy="12" r="9"/><path d="M9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.7.4-1 .9-1 1.7M12 17v.01"/>',
  link: '<path d="M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1"/><path d="M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1"/>',
  arrow: '<path d="M5 12h14M13 6l6 6-6 6"/>',
  refresh: '<path d="M20 11a8 8 0 1 0-2.3 5.7"/><path d="M20 4v7h-7"/>',
  file: '<path d="M7 3h7l5 5v13H7z"/><path d="M14 3v5h5"/>',
  bolt: '<path d="M13 2 4 14h7l-1 8 9-12h-7z"/>',
  home: '<path d="M3 11.5 12 4l9 7.5"/><path d="M5.5 10v10h13V10"/><path d="M10 20v-6h4v6"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
};

export function icon(name, cls = 'h-4 w-4') {
  const svg = document.createElementNS(SVG_NS, 'svg');
  svg.setAttribute('viewBox', '0 0 24 24');
  svg.setAttribute('fill', 'none');
  svg.setAttribute('stroke', 'currentColor');
  svg.setAttribute('stroke-width', '2');
  svg.setAttribute('stroke-linecap', 'round');
  svg.setAttribute('stroke-linejoin', 'round');
  svg.setAttribute('aria-hidden', 'true');
  svg.setAttribute('class', cls);
  // Las rutas son constantes del propio código, no datos externos.
  svg.innerHTML = ICONS[name] || '';
  return svg;
}

/** Crea un elemento. props: class, text, on{Evento}, dataset, cualquier atributo. */
export function el(tag, props = {}, ...children) {
  const node = document.createElement(tag);
  for (const [key, value] of Object.entries(props || {})) {
    if (value === undefined || value === null || value === false) continue;
    if (key === 'class') node.className = value;
    else if (key === 'text') node.textContent = value;
    else if (key.startsWith('on') && typeof value === 'function') node.addEventListener(key.slice(2).toLowerCase(), value);
    else if (key === 'dataset') Object.assign(node.dataset, value);
    else node.setAttribute(key, value === true ? '' : String(value));
  }
  for (const child of children.flat()) {
    if (child === undefined || child === null || child === false) continue;
    node.append(child instanceof Node ? child : document.createTextNode(String(child)));
  }
  return node;
}

export function clear(node) {
  while (node.firstChild) node.removeChild(node.firstChild);
  return node;
}

export const STATUS = {
  CONFIRMED: { label: 'Confirmado', cls: 'chip-ok', icon: 'check' },
  REFUTED: { label: 'Refutado', cls: 'chip-bad', icon: 'cross' },
  SUSPICIOUS: { label: 'Sospechoso', cls: 'chip-warn', icon: 'alert' },
  UNVERIFIABLE: { label: 'No verificable', cls: 'chip-muted', icon: 'help' },
};

export const RISK = {
  HIGH: { label: 'Riesgo alto', cls: 'chip-bad', level: 3 },
  MEDIUM: { label: 'Riesgo medio', cls: 'chip-warn', level: 2 },
  LOW: { label: 'Riesgo bajo', cls: 'chip-ok', level: 1 },
  UNKNOWN: { label: 'Sin determinar', cls: 'chip-muted', level: 0 },
};

export const CASE_STATUS = {
  OPEN: { label: 'Abierto', cls: 'chip-info' },
  INVESTIGATING: { label: 'Investigando', cls: 'chip-info' },
  COMPLETED: { label: 'Completado', cls: 'chip-ok' },
  PARTIAL: { label: 'Resultado parcial', cls: 'chip-warn' },
  FAILED: { label: 'Falló', cls: 'chip-bad' },
};

export const VERDICT = {
  ACCEPTED: 'Auditoría aprobada',
  NEEDS_MORE_EVIDENCE: 'Auditoría pidió más evidencia',
  INCONCLUSIVE: 'No concluyente',
};

export const AGENTS = {
  'visual-agent': { name: 'Agente visual', short: 'Visual', icon: 'eye' },
  'investigator-agent': { name: 'Agente investigador', short: 'Investigador', icon: 'search' },
  'auditor-agent': { name: 'Agente auditor', short: 'Auditor', icon: 'shield' },
  coordinator: { name: 'Coordinador', short: 'Coordinador', icon: 'radar' },
};

export const CLAIM_TYPES = {
  URL: 'Enlace',
  SENDER: 'Remitente',
  ORGANIZATION: 'Organización',
  URGENCY: 'Urgencia',
  CREDENTIAL_REQUEST: 'Pide credenciales',
  PAYMENT_REQUEST: 'Pide pago',
  OFFICIAL_ASSERTION: 'Afirma ser oficial',
  OTHER: 'Otro',
};

export function statusChip(status) {
  const s = STATUS[status] || STATUS.UNVERIFIABLE;
  return el('span', { class: `chip ${s.cls}` }, icon(s.icon, 'h-3.5 w-3.5'), s.label);
}

export function riskChip(risk) {
  const r = RISK[risk] || RISK.UNKNOWN;
  return el('span', { class: `chip ${r.cls}` }, r.label);
}

export function agentBadge(agentId) {
  const a = AGENTS[agentId] || { name: agentId || 'Sistema', short: agentId || 'Sistema', icon: 'bolt' };
  return el('span', { class: 'inline-flex items-center gap-1.5 text-xs font-semibold text-primary' }, icon(a.icon, 'h-3.5 w-3.5'), a.short);
}

export function fmtTime(iso) {
  if (!iso) return '—';
  return new Date(iso).toLocaleTimeString('es-PE', { hour: '2-digit', minute: '2-digit', second: '2-digit' });
}

export function fmtDateTime(iso) {
  if (!iso) return '—';
  return new Date(iso).toLocaleString('es-PE', { dateStyle: 'medium', timeStyle: 'short' });
}

export function fmtBytes(n) {
  if (n < 1024) return `${n} B`;
  if (n < 1048576) return `${(n / 1024).toFixed(0)} KB`;
  return `${(n / 1048576).toFixed(1)} MB`;
}

export function toast(message, kind = 'info') {
  const box = document.getElementById('toasts');
  const cls = kind === 'error' ? 'border-bad/50 text-bad' : kind === 'ok' ? 'border-ok/50 text-ok' : 'border-line text-ink';
  const node = el('div', { class: `pointer-events-auto slide-in rounded-xl border ${cls} bg-surface px-4 py-3 text-sm shadow-lg`, role: kind === 'error' ? 'alert' : 'status' }, message);
  box.append(node);
  setTimeout(() => node.remove(), kind === 'error' ? 8000 : 4500);
}

/** Bloque para estados de carga / vacío / error. */
export function stateBox(kind, title, detail, action) {
  const tone = kind === 'error' ? 'text-bad' : 'text-muted';
  return el('div', { class: 'rounded-xl2 border border-dashed border-line p-6 text-center', role: kind === 'error' ? 'alert' : null },
    el('p', { class: `font-semibold ${kind === 'error' ? 'text-bad' : 'text-ink'}`, text: title }),
    detail ? el('p', { class: `mt-1 text-sm ${tone}`, text: detail }) : null,
    action || null);
}

export function skeleton(lines = 3) {
  return el('div', { class: 'space-y-2', 'aria-hidden': 'true' }, Array.from({ length: lines }, (_, i) =>
    el('div', { class: `skeleton h-4 ${i === lines - 1 ? 'w-2/3' : 'w-full'}` })));
}

/** Confirmacion modal para acciones destructivas. Devuelve una promesa: true si la persona confirma. */
export function confirmDialog({ title, message, confirmLabel = 'Eliminar' }) {
  return new Promise((resolve) => {
    const dlg = el('dialog', { class: 'confirm', 'aria-label': title });
    let answer = false;
    dlg.append(el('div', { class: 'p-5' }, el('h3', { class: 'text-lg font-extrabold', text: title }), el('p', { class: 'mt-2 text-base text-muted', text: message }),
      el('div', { class: 'mt-5 flex justify-end gap-2' },
        el('button', { type: 'button', class: 'btn btn-ghost', autofocus: true, onclick: () => dlg.close() }, 'Cancelar'),
        el('button', { type: 'button', class: 'btn btn-danger', onclick: () => { answer = true; dlg.close(); } }, confirmLabel))));
    dlg.addEventListener('close', () => { dlg.remove(); resolve(answer); });
    document.body.append(dlg);
    dlg.showModal();
  });
}
