// Navegacion comun de un caso: una sola fila de pestanas (Investigacion, Inspector A2A, Comparar) en vez de botones sueltos.
// Las vistas del caso comparten esta barra para que siempre se sepa donde se esta y como pasar de una a otra.
import { el } from '../ui.js';

const TABS = [['investigation', 'Investigación', ''], ['a2a', 'Inspector A2A', '/a2a'], ['compare', 'Comparar', '/compare']];

export function caseTabs(caseId, active) {
  return el('nav', { class: 'case-tabs', 'aria-label': 'Secciones de la investigación' }, TABS.map(([key, label, path]) =>
    el('a', { href: `#/case/${caseId}${path}`, class: 'case-tab', 'aria-current': key === active ? 'page' : null, text: label })));
}

/** Cabecera de las vistas secundarias del caso: volver al inicio, titulo del caso y pestanas. */
export function caseHeader(caseId, title, active) {
  return el('div', { class: 'case-header' },
    el('a', { href: '#/', class: 'text-sm font-semibold text-muted hover:text-ink', 'aria-label': 'Volver al inicio' }, '←'),
    el('p', { class: 'min-w-0 flex-1 truncate text-base font-bold', title, text: title }),
    caseTabs(caseId, active));
}
