// Navegacion de un caso en dos niveles, para no mezclar dos conceptos distintos:
//  - Nivel 1 (siempre): nombre y estado real del caso + vistas del caso (Recorrido, Inspector A2A, Comparar) como enlaces de navegacion.
//  - Nivel 2 (solo en Recorrido): etapas del recorrido de los agentes. Lo aporta quien muestra el recorrido.
// Las vistas son rutas (aria-current="page"); las etapas son estado dentro de Recorrido (aria-current="step").
import { el, CASE_STATUS } from '../ui.js';

const VIEWS = [['journey', 'Recorrido', ''], ['a2a', 'Inspector A2A', '/a2a'], ['compare', 'Comparar', '/compare']];

export function caseViews(caseId, active) {
  return el('nav', { class: 'case-views', 'aria-label': 'Vistas del caso' }, VIEWS.map(([key, label, path]) =>
    el('a', { href: `#/case/${caseId}${path}`, class: 'case-view', 'aria-current': key === active ? 'page' : null, text: label })));
}

/** Piezas del encabezado: [nivel 1, nivel 2 (opcional)]. `stages` es el nodo de etapas, solo para la vista Recorrido. */
export function caseBarParts(caseId, caseFile, active, stages = null) {
  const status = CASE_STATUS[caseFile.status] || CASE_STATUS.OPEN;
  return [
    el('div', { class: 'case-bar-top' },
      el('div', { class: 'case-bar-id' },
        el('a', { href: '#/', class: 'case-back', 'aria-label': 'Volver al inicio', title: 'Volver al inicio' }, '←'),
        el('h1', { class: 'case-bar-title', text: caseFile.title }),
        el('span', { class: `chip ${status.cls}`, text: status.label })),
      caseViews(caseId, active)),
    stages ? el('div', { class: 'case-bar-stages' }, el('span', { class: 'stages-label', text: 'Etapas del recorrido' }), stages) : null,
  ];
}

/** Encabezado completo para las vistas sin etapas (Inspector A2A y Comparar). */
export function caseHeader(caseId, caseFile, active) {
  return el('header', { class: 'case-bar' }, ...caseBarParts(caseId, caseFile, active));
}
