// Comparar ejecuciones: dos corridas del mismo caso lado a lado, con metricas reales. Sirve para ver la variabilidad de un LLM
// local ante la misma evidencia. Solo lectura; no interpreta mas alla de las diferencias calculadas.
import { api } from '../api.js';
import { el, clear, stateBox, statusChip, riskChip, VERDICT } from '../ui.js';
import { displayName } from '../visual/agents.js';
import { fmtMs } from '../visual/components.js';
import { buildRuns, diffRuns, teamContrast } from '../visual/compare.js';
import { caseHeader } from './casenav.js';

const AGENTS = ['visual-agent', 'investigator-agent', 'auditor-agent'];
const signed = (n, fmt = String) => (n == null ? '—' : n === 0 ? 'igual' : `${n > 0 ? '+' : '−'}${fmt(Math.abs(n))}`);

export async function renderCompare(root, caseId) {
  const ui = { runs: [], title: '', caseFile: null, a: null, b: null, error: null, report: null, solo: null, soloBusy: false, soloError: null, soloStart: 0, soloTimer: null };
  const byId = (id) => ui.runs.find((r) => r.id === id);
  const view = el('div', { class: 'compare-page space-y-4' }, el('div', { class: 'skeleton h-40 w-full', role: 'status', 'aria-label': 'Cargando' }));
  root.append(view);

  try {
    const [report, events, solo] = await Promise.all([api.caseReport(caseId), api.history(caseId), api.soloAnalysis(caseId).catch(() => null)]);
    ui.report = report;
    ui.solo = solo;
    ui.title = report.caseFile.title;
    ui.caseFile = report.caseFile;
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
    return el('header', {},
      caseHeader(caseId, ui.caseFile, 'compare'),
      el('h2', { class: 'text-3xl font-black tracking-tight', text: 'Comparar' }),
      el('p', { class: 'max-w-3xl text-muted', text: 'Dos contrastes con datos reales de este caso: el equipo de agentes frente a una IA sola, y una ejecución frente a otra.' }));
  }

  /** Encabezado de la segunda seccion, con los selectores de ejecucion. */
  function runsHeader() {
    return el('div', { class: 'flex flex-wrap items-end justify-between gap-3' },
      el('div', {},
        el('h3', { class: 'text-xl font-black', text: 'Una ejecución contra otra' }),
        el('p', { class: 'max-w-3xl text-muted', text: 'Cuánto varía un modelo local al repetir la investigación, y qué cambia cuando cambia la evidencia.' })),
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

  async function runSolo() {
    ui.soloBusy = true; ui.soloError = null; ui.soloStart = Date.now();
    ui.soloTimer = setInterval(() => { const t = document.getElementById('solo-elapsed'); if (t) t.textContent = `${Math.round((Date.now() - ui.soloStart) / 1000)} s`; }, 1000);
    draw();
    try { ui.solo = await api.runSoloAnalysis(caseId); } catch (e) { ui.soloError = e.message; }
    clearInterval(ui.soloTimer);
    ui.soloBusy = false;
    draw();
  }

  function metric(label, value) {
    return el('div', { class: 'solo-metric' }, el('dt', { class: 'text-xs font-semibold uppercase tracking-wide text-muted', text: label }), el('dd', { class: 'font-mono text-lg font-bold', text: String(value) }));
  }

  function soloPanel() {
    const team = teamContrast(ui.runs, ui.report.findings);
    const running = ui.report.caseFile.status === 'INVESTIGATING';
    const solo = ui.solo;
    const hasEvidence = (ui.report.evidences || []).length > 0;
    const teamCard = el('article', { class: 'panel space-y-2 solo-card', 'data-kind': 'team' },
      el('p', { class: 'text-xs font-bold uppercase tracking-wide text-muted', text: 'Equipo de agentes · última ejecución' }),
      team ? el('div', { class: 'space-y-2' },
        el('div', { class: 'flex flex-wrap items-center gap-2' }, riskChip(team.risk), el('span', { class: 'text-sm font-semibold', text: VERDICT[team.verdict] || 'Sin veredicto' })),
        el('dl', { class: 'solo-metrics' }, metric('Fuentes consultadas', team.sources), metric('Pasos Java', team.steps), metric('Hallazgos verificados', team.findings), metric('Tiempo', fmtMs(team.durationMs))),
        el('p', { class: 'text-sm text-muted', text: `Evidencia: ${team.evidence || 'no registrada'}. Lumen extrae, Nexo verifica con herramientas Java y Argos audita.` }))
        : el('p', { class: 'text-sm text-muted', text: 'Este caso todavía no tiene una ejecución terminada del equipo.' }));
    let soloBody;
    if (ui.soloBusy) {
      soloBody = el('p', { class: 'text-base font-semibold', role: 'status' }, 'Gemma está analizando… ', el('span', { id: 'solo-elapsed', class: 'font-mono', text: '0 s' }),
        el('span', { class: 'block text-sm font-normal text-muted', text: 'Una sola llamada en CPU: puede tardar entre 20 y 60 s.' }));
    } else if (solo) {
      soloBody = el('div', { class: 'space-y-2' },
        el('div', { class: 'flex flex-wrap items-center gap-2' }, riskChip(solo.risk), el('span', { class: 'chip chip-muted', text: 'Sin auditoría' })),
        el('p', { class: 'text-base font-semibold', text: solo.summary }),
        solo.reasons.length ? el('ul', { class: 'list-disc space-y-0.5 pl-5 text-sm' }, solo.reasons.map((r) => el('li', { text: r }))) : null,
        solo.actions.length ? el('div', {}, el('p', { class: 'text-xs font-bold uppercase tracking-wide text-muted', text: 'Qué recomienda' }), el('ul', { class: 'list-disc space-y-0.5 pl-5 text-sm' }, solo.actions.map((r) => el('li', { text: r })))) : null,
        el('dl', { class: 'solo-metrics' }, metric('Fuentes consultadas', 0), metric('Pasos Java', 0), metric('Hallazgos verificados', 0), metric('Tiempo', fmtMs(solo.durationMs))),
        el('p', { class: 'text-sm text-muted', text: `${solo.method} Modelo: ${solo.model}. Evidencia: ${solo.evidenceName}.` }));
    } else {
      soloBody = el('p', { class: 'text-sm text-muted', text: 'Todavía no se ha ejecutado. Pasa la misma evidencia por una sola llamada a Gemma, sin herramientas, fuentes ni auditoría.' });
    }
    const soloCard = el('article', { class: 'panel space-y-2 solo-card', 'data-kind': 'solo' },
      el('p', { class: 'text-xs font-bold uppercase tracking-wide text-muted', text: 'Una IA sola' }), soloBody,
      ui.soloError ? el('p', { class: 'text-sm font-semibold text-bad', role: 'alert', text: ui.soloError }) : null,
      el('button', { type: 'button', class: 'btn btn-primary !min-h-0 !px-4 !py-2', disabled: (ui.soloBusy || running || !hasEvidence) || null, onclick: runSolo },
        solo ? 'Volver a analizar' : 'Analizar con una IA sola'),
      running ? el('p', { class: 'text-xs text-muted', text: 'Hay una investigación en curso: espera a que termine para no falsear los tiempos.' }) : null,
      !hasEvidence ? el('p', { class: 'text-xs text-muted', text: 'El caso no tiene evidencia que analizar.' }) : null);
    const notes = [];
    if (team && solo && !ui.soloBusy) {
      notes.push(team.risk === solo.risk
        ? `Ambos llegan al mismo riesgo (${team.risk}), pero solo el equipo lo respalda con ${team.sources} fuente(s) y ${team.steps} verificaciones Java.`
        : `Los métodos difieren: el equipo concluye ${team.risk} y la IA sola ${solo.risk}.`);
      if (team.evidence && solo.evidenceName && team.evidence !== solo.evidenceName) {
        notes.push(`Ojo: el equipo analizó "${team.evidence}" y la IA sola "${solo.evidenceName}"; no es la misma evidencia.`);
      }
    }
    return el('section', { class: 'compare-section space-y-3', 'aria-label': 'Equipo de agentes frente a una IA sola' },
      el('h3', { class: 'text-xl font-black', text: 'Equipo de agentes vs una IA sola' }),
      el('p', { class: 'max-w-3xl text-muted', text: 'La misma evidencia con dos métodos. La diferencia no es qué tan bien suena la respuesta, sino qué puede comprobarse: fuentes consultadas, verificaciones y auditoría.' }),
      el('div', { class: 'grid gap-3 md:grid-cols-2' }, teamCard, soloCard),
      ...notes.map((n) => el('p', { class: n.startsWith('Ojo') ? 'compare-warn' : 'compare-insight', role: 'status', text: n })));
  }

  function draw() {
    clear(view);
    if (ui.error) { view.append(stateBox('error', 'No se pudo cargar la comparación', ui.error, el('a', { href: '#/', class: 'btn btn-ghost mt-4' }, 'Volver al inicio'))); return; }
    view.append(head(), soloPanel());
    const second = el('section', { class: 'compare-section space-y-3', 'aria-label': 'Una ejecución contra otra' }, runsHeader());
    view.append(second);
    if (ui.runs.length < 2) {
      second.append(stateBox('empty', 'Se necesitan al menos dos ejecuciones terminadas',
        ui.runs.length ? 'Vuelve a investigar el caso (cambiando la evidencia o repitiendo) y aquí verás cuánto cambió.' : 'Este caso aún no tiene ejecuciones terminadas.',
        el('a', { href: `#/case/${caseId}`, class: 'btn btn-ghost mt-4' }, 'Volver a la investigación')));
      return;
    }
    const a = byId(ui.a);
    const b = byId(ui.b);
    if (a.id === b.id) { second.append(stateBox('empty', 'Elige dos ejecuciones distintas', 'La referencia y la comparada son la misma.')); return; }
    const d = diffRuns(a, b);
    second.append(insight(a, b, d), el('div', { class: 'grid gap-3 md:grid-cols-2' }, runCard(a, 'Referencia'), runCard(b, 'Comparada')), diffTable(a, b, d), bars(a, b), findings(d));
  }

  return () => clearInterval(ui.soloTimer);
}
