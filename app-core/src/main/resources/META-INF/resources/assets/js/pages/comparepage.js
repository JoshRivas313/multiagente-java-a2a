// Comparar ejecuciones: dos corridas del mismo caso lado a lado, con metricas reales. Sirve para ver la variabilidad de un LLM
// local ante la misma evidencia. Solo lectura; no interpreta mas alla de las diferencias calculadas.
import { api } from '../api.js';
import { el, clear, stateBox, statusChip, riskChip, VERDICT } from '../ui.js';
import { displayName } from '../visual/agents.js';
import { fmtMs } from '../visual/components.js';
import { buildRuns, diffRuns } from '../visual/compare.js';

const AGENTS = ['visual-agent', 'investigator-agent', 'auditor-agent'];
const signed = (n, fmt = String) => (n == null ? '—' : n === 0 ? 'igual' : `${n > 0 ? '+' : '−'}${fmt(Math.abs(n))}`);

export async function renderCompare(root, caseId) {
  const ui = { runs: [], title: '', a: null, b: null, error: null };
  const byId = (id) => ui.runs.find((r) => r.id === id);
  const view = el('div', { class: 'compare-page space-y-4' }, el('div', { class: 'skeleton h-40 w-full', role: 'status', 'aria-label': 'Cargando' }));
  root.append(view);

  try {
    const [report, events] = await Promise.all([api.caseReport(caseId), api.history(caseId)]);
    ui.title = report.caseFile.title;
    ui.runs = buildRuns(report.investigations, report.tasks, events).filter((r) => r.status !== 'RUNNING');
    if (ui.runs.length >= 2) { ui.a = ui.runs[ui.runs.length - 2].id; ui.b = ui.runs[ui.runs.length - 1].id; }
  } catch (e) {
    ui.error = e.message || 'No se pudo cargar el caso';
  }
  draw();

  function picker(label, value, onPick) {
    return el('label', { class: 'text-sm font-semibold' }, `${label} `,
      el('select', { class: 'input !w-auto !py-1.5', onchange: (e) => onPick(e.target.value) },
        ui.runs.map((r) => el('option', { value: r.id, selected: r.id === value || null, text: `Ejecución ${r.index} · ${r.risk || r.status}` }))));
  }

  function head() {
    return el('header', { class: 'flex flex-wrap items-end justify-between gap-3' },
      el('div', {},
        el('a', { href: `#/case/${caseId}`, class: 'text-sm font-semibold text-muted hover:text-ink' }, `← ${ui.title}`),
        el('h2', { class: 'text-3xl font-black tracking-tight', text: 'Comparar ejecuciones' }),
        el('p', { class: 'max-w-3xl text-muted', text: 'Dos ejecuciones del mismo caso, lado a lado, con las métricas reales de cada una. Sirve para ver cuánto varía un modelo local y qué cambia cuando cambia la evidencia.' })),
      ui.runs.length >= 2 ? el('div', { class: 'flex flex-wrap items-center gap-3' },
        picker('Referencia', ui.a, (v) => { ui.a = v; draw(); }), picker('Comparada', ui.b, (v) => { ui.b = v; draw(); })) : null);
  }

  function runCard(r, tag) {
    return el('article', { class: 'panel space-y-2', 'aria-label': `${tag}: ejecución ${r.index}` },
      el('p', { class: 'text-xs font-bold uppercase tracking-wide text-muted', text: `${tag} · Ejecución ${r.index}` }),
      el('div', { class: 'flex flex-wrap items-center gap-2' }, riskChip(r.risk), el('span', { class: 'text-sm font-semibold', text: VERDICT[r.verdict] || r.verdict || 'Sin veredicto' })),
      el('dl', { class: 'grid grid-cols-2 gap-x-4 gap-y-1 text-sm' },
        ...[['Evidencia analizada', r.evidence || 'no registrada'], ['Duración total', fmtMs(r.durationMs)], ['Rondas de auditoría', r.rounds ?? '—'], ['Pasos con herramientas Java', r.steps], ['Pasos que completó Java (GUARD)', r.guard], ['Hallazgos vigentes', r.findings.length]]
          .flatMap(([k, v]) => [el('dt', { class: 'text-muted', text: k }), el('dd', { class: 'font-mono font-semibold', text: String(v) })])));
  }

  function bars(a, b) {
    const max = Math.max(1, ...AGENTS.flatMap((id) => [a.agents[id].ms, b.agents[id].ms]));
    const row = (r, tag, id) => {
      const v = r.agents[id].ms;
      return el('div', { class: 'compare-bar-row' }, el('span', { class: 'w-16 text-xs font-semibold text-muted', text: tag }),
        el('span', { class: 'compare-bar-track' }, el('span', { class: 'compare-bar', 'data-run': tag, style: `width:${Math.max(2, (v / max) * 100)}%` })),
        el('span', { class: 'w-28 text-right font-mono text-sm', text: `${fmtMs(v)} · ${r.agents[id].steps} pasos` }));
    };
    return el('section', { class: 'panel space-y-3' }, el('h3', { class: 'text-base font-bold', text: 'Tiempo trabajado por cada agente' }),
      ...AGENTS.map((id) => el('div', { class: 'space-y-1' }, el('p', { class: 'font-bold', text: displayName(id) }), row(a, 'Ref.', id), row(b, 'Comp.', id))),
      el('p', { class: 'text-xs text-muted', text: 'Suma de la duración de las tareas A2A de cada agente. Las llamadas a Gemma en CPU explican casi todo el tiempo.' }));
  }

  function findings(d) {
    const list = (title, items, empty) => el('div', {}, el('p', { class: 'mb-1 text-sm font-bold', text: `${title} (${items.length})` }),
      items.length ? el('ul', { class: 'space-y-1' }, items.map((f) => el('li', { class: 'flex flex-wrap items-center gap-2 text-sm' }, statusChip(f.status), el('span', { class: 'break-words', text: f.subject || '—' }))))
        : el('p', { class: 'text-sm text-muted', text: empty }));
    return el('section', { class: 'panel' }, el('h3', { class: 'mb-2 text-base font-bold', text: 'Hallazgos: ¿llegaron a lo mismo?' }),
      el('p', { class: 'mb-2 text-xs text-muted', text: 'Se comparan por sujeto verificado y estado final (por ejemplo, el dominio X "Sospechoso").' }),
      el('div', { class: 'grid gap-4 md:grid-cols-3' },
        list('En ambas', d.common, 'Ningún hallazgo coincide.'), list('Solo en la referencia', d.onlyA, 'Nada exclusivo.'), list('Solo en la comparada', d.onlyB, 'Nada exclusivo.')));
  }

  function diffTable(a, b, d) {
    const rows = [
      ['Riesgo final', d.sameRisk ? 'Igual' : 'Distinto'],
      ['Veredicto de auditoría', d.sameVerdict ? 'Igual' : 'Distinto'],
      ['Duración total', signed(d.durationDeltaMs, fmtMs)],
      ['Rondas de auditoría', signed(d.roundsDelta)],
      ['Pasos con herramientas', signed(d.stepsDelta)],
      ['Pasos que completó Java', signed(d.guardDelta)],
    ];
    return el('section', { class: 'panel' }, el('h3', { class: 'mb-2 text-base font-bold', text: 'Diferencia (comparada respecto a la referencia)' }),
      el('ul', { class: 'grid grid-cols-2 gap-x-4 gap-y-1.5 md:grid-cols-3' }, rows.map(([k, v]) =>
        el('li', { class: 'compare-delta' }, el('span', { class: 'text-xs font-semibold uppercase tracking-wide text-muted', text: k }), el('span', { class: 'font-mono text-lg font-bold', text: v })))));
  }

  function insight(a, b, d) {
    const parts = [d.sameRisk ? `Las dos ejecuciones llegaron al mismo riesgo (${a.risk}).` : `El riesgo cambió de ${a.risk} a ${b.risk}.`,
      d.sameVerdict ? 'El veredicto de la auditoría coincide.' : 'El veredicto de la auditoría no coincide.',
      d.durationDeltaMs == null ? null : `La comparada tardó ${d.durationDeltaMs === 0 ? 'lo mismo' : `${fmtMs(Math.abs(d.durationDeltaMs))} ${d.durationDeltaMs < 0 ? 'menos' : 'más'}`}.`];
    const warn = d.sameEvidence ? null : 'Ojo: las dos ejecuciones analizaron evidencias distintas, así que la comparación de hallazgos no es entre iguales.';
    return el('div', { class: 'space-y-2' }, el('p', { class: 'compare-insight', role: 'status', text: parts.filter(Boolean).join(' ') }),
      warn ? el('p', { class: 'compare-warn', role: 'note', text: warn }) : el('p', { class: 'text-sm text-muted', text: 'Ambas ejecuciones analizaron la misma evidencia: las diferencias vienen del modelo.' }));
  }

  function draw() {
    clear(view);
    if (ui.error) { view.append(stateBox('error', 'No se pudo cargar la comparación', ui.error, el('a', { href: '#/', class: 'btn btn-ghost mt-4' }, 'Volver al inicio'))); return; }
    view.append(head());
    if (ui.runs.length < 2) {
      view.append(stateBox('empty', 'Se necesitan al menos dos ejecuciones terminadas',
        ui.runs.length ? 'Vuelve a investigar el caso (cambiando la evidencia o repitiendo) y aquí verás cuánto cambió.' : 'Este caso aún no tiene ejecuciones terminadas.',
        el('a', { href: `#/case/${caseId}`, class: 'btn btn-ghost mt-4' }, 'Volver a la investigación')));
      return;
    }
    const a = byId(ui.a);
    const b = byId(ui.b);
    if (a.id === b.id) { view.append(stateBox('empty', 'Elige dos ejecuciones distintas', 'La referencia y la comparada son la misma.')); return; }
    const d = diffRuns(a, b);
    view.append(insight(a, b, d), el('div', { class: 'grid gap-3 md:grid-cols-2' }, runCard(a, 'Referencia'), runCard(b, 'Comparada')), diffTable(a, b, d), bars(a, b), findings(d));
  }

  return null;
}
