// Comparar: laboratorio de comparacion con datos reales de un caso. Dos experimentos separados que no mezclan sus resultados:
//  01 - Equipo de agentes vs Gemma sola (la misma evidencia, dos metodos).
//  02 - Una ejecucion contra otra (que tan consistente es repetir la investigacion).
// No declara ganadores ni calcula puntajes: muestra lo medido, lo que cada enfoque puede verificar y sus limites.
import { api } from '../api.js';
import { el, clear, icon, riskChip, statusChip, VERDICT, CLAIM_TYPES, fmtDateTime, fmtBytes } from '../ui.js';
import { displayName, character } from '../visual/agents.js';
import { fmtMs } from '../visual/components.js';
import { buildRuns, diffRuns, teamState, soloState, compareApproaches, configLabel, verifiedFacts } from '../visual/compare.js';
import { caseHeader } from './casenav.js';

const AGENTS = ['visual-agent', 'investigator-agent', 'auditor-agent'];
const POLL_MS = 4000;
const TEAM_STATUS = {
  none: { label: 'Sin ejecutar', cls: 'chip-muted' }, running: { label: 'En ejecución', cls: 'chip-info' }, completed: { label: 'Completado', cls: 'chip-ok' },
  partial: { label: 'Resultado parcial', cls: 'chip-warn' }, error: { label: 'Con error', cls: 'chip-bad' },
};
const SOLO_STATUS = {
  none: { label: 'Sin ejecutar', cls: 'chip-muted' }, running: { label: 'En ejecución', cls: 'chip-info' }, completed: { label: 'Completado', cls: 'chip-ok' },
  error: { label: 'Con error', cls: 'chip-bad' }, insufficient: { label: 'Datos insuficientes', cls: 'chip-muted' }, blocked: { label: 'En espera', cls: 'chip-muted' },
};
const delta = (n, fmt = String) => (n == null ? '—' : n === 0 ? 'igual' : `${n > 0 ? '+' : '−'}${fmt(Math.abs(n))}`);
const auditText = (verdict, rounds) => `${VERDICT[verdict] || verdict || 'Sin veredicto'}${rounds ? ` · ${rounds} ronda${rounds === 1 ? '' : 's'}` : ''}`;

export async function renderCompare(root, caseId) {
  const ui = {
    report: null, runsAll: [], solo: null, soloBusy: false, soloError: null, soloStart: 0, soloTimer: null, pollTimer: null,
    a: null, b: null, error: null, teamError: null, teamStarting: false,
  };
  const view = el('div', { class: 'cmp-page space-y-6' }, el('div', { class: 'skeleton h-40 w-full', role: 'status', 'aria-label': 'Cargando' }));
  root.append(view);

  // ------------------------------------------------------------------------------------------ datos
  async function load() {
    try {
      const [report, events, solo] = await Promise.all([api.caseReport(caseId), api.history(caseId), api.soloAnalysis(caseId).catch(() => null)]);
      ui.report = report;
      if (!ui.soloBusy) ui.solo = solo || ui.solo;
      ui.runsAll = buildRuns(report.investigations, report.tasks, events);
      const done = ui.runsAll.filter((r) => r.status !== 'RUNNING');
      if (!done.some((r) => r.id === ui.a) || !done.some((r) => r.id === ui.b) || ui.a === ui.b) {
        ui.a = done.length >= 2 ? done[done.length - 2].id : null;
        ui.b = done.length >= 2 ? done[done.length - 1].id : null;
      }
      ui.error = null;
    } catch (e) {
      ui.error = e.message || 'No se pudo cargar el caso';
    }
    draw();
    clearTimeout(ui.pollTimer);
    if (ui.report && (ui.report.caseFile.status === 'INVESTIGATING' || ui.runsAll.some((r) => r.status === 'RUNNING'))) ui.pollTimer = setTimeout(load, POLL_MS);
  }

  /** Lanza una ejecucion del equipo con una configuracion concreta (sobre la evidencia que ya esta en el caso). */
  async function runTeam(options) {
    ui.teamError = null;
    ui.teamStarting = true;
    draw();
    try { await api.startInvestigation(caseId, options); } catch (e) { ui.teamError = e.message; }
    ui.teamStarting = false;
    await load();
  }

  async function runSolo() {
    ui.soloBusy = true; ui.soloError = null; ui.soloStart = Date.now();
    ui.soloTimer = setInterval(() => { const t = document.getElementById('solo-elapsed'); if (t) t.textContent = `${Math.round((Date.now() - ui.soloStart) / 1000)} s`; }, 1000);
    draw();
    try { ui.solo = await api.runSoloAnalysis(caseId); } catch (e) { ui.soloError = e.message; }
    clearInterval(ui.soloTimer);       // el indicador de carga termina en cuanto responde el backend
    ui.soloBusy = false;
    draw();
  }

  // ------------------------------------------------------------------------------------------ piezas compartidas
  function expHeader(n, title, question) {
    return el('header', { class: 'cmp-exp-head' }, el('p', { class: 'cmp-kicker', text: `Experimento ${n}` }), el('h3', { text: title }), el('p', { class: 'cmp-question', text: question }));
  }

  function metric(label, value, { big = false } = {}) {
    return el('div', { class: `cmp-metric ${big ? 'is-big' : ''}` }, el('dt', { text: label }), el('dd', { text: String(value) }));
  }

  function emptySlot(title, detail, extra) {
    return el('div', { class: 'cmp-empty' }, icon('help', 'h-7 w-7'), el('p', { class: 'cmp-empty-t', text: title }), detail ? el('p', { class: 'cmp-empty-d', text: detail }) : null, extra || null);
  }

  /** Panel simetrico: mismas franjas (cabecera, evaluacion, tiempo y auditoria, contadores, capacidades, accion) para ambos enfoques. */
  function panel({ kind, title, sub, visuals, status, evaluation, time, audit, counters, caption, caps, footer }) {
    return el('article', { class: 'cmp-panel', 'data-kind': kind, 'aria-label': title },
      el('div', { class: 'cmp-panel-head' }, el('div', { class: 'cmp-visuals', 'aria-hidden': 'true' }, visuals),
        el('div', { class: 'min-w-0 flex-1' }, el('h4', { text: title }), el('p', { class: 'text-sm text-muted', text: sub })),
        el('span', { class: `chip ${status.cls}`, text: status.label })),
      el('div', { class: 'cmp-eval' }, evaluation),
      el('dl', { class: 'cmp-key' }, metric('Duración', time, { big: true }), metric('Auditoría', audit)),
      el('dl', { class: 'cmp-counters' }, counters.map(([k, v]) => metric(k, v))),
      el('p', { class: 'cmp-caption', text: caption }),
      el('p', { class: 'cmp-caps' }, caps.map((c) => el('span', { class: 'chip chip-muted', text: c }))),
      el('div', { class: 'cmp-foot' }, footer));
  }

  // ------------------------------------------------------------------------------------------ evidencia compartida
  function evidenceBlock(team) {
    const r = ui.report;
    const evs = r.evidences || [];
    const names = new Set(evs.map((e) => e.name));
    const notes = [];
    if (team.run && team.run.evidence && evs.length && !names.has(team.run.evidence)) notes.push(`El equipo analizó «${team.run.evidence}», pero la evidencia actual del caso es «${[...names].join(', ')}».`);
    if (ui.solo && evs.length && !names.has(ui.solo.evidenceName)) notes.push(`Gemma sola analizó «${ui.solo.evidenceName}», pero la evidencia actual del caso es «${[...names].join(', ')}».`);
    if (team.run && team.run.evidence && ui.solo && team.run.evidence !== ui.solo.evidenceName) notes.push('El equipo y Gemma sola no analizaron la misma evidencia: la comparación no es entre iguales.');
    return el('section', { class: 'cmp-evidence', 'aria-label': 'Evidencia compartida' },
      el('div', { class: 'cmp-evidence-head' },
        el('div', {}, el('p', { class: 'cmp-kicker', text: 'Evidencia compartida' }), el('p', { class: 'text-lg font-bold', text: r.caseFile.title })),
        el('span', { class: 'chip chip-muted', text: `${evs.length} archivo${evs.length === 1 ? '' : 's'}` })),
      evs.length ? el('ul', { class: 'cmp-evidence-list' }, evs.map((e) => el('li', {},
        e.kind === 'IMAGE' ? el('img', { class: 'cmp-thumb', src: e.contentUrl, alt: `Vista previa de ${e.name}`, loading: 'lazy' }) : el('span', { class: 'cmp-thumb cmp-thumb-ico' }, icon('file', 'h-7 w-7')),
        el('div', { class: 'min-w-0' }, el('p', { class: 'break-words font-semibold', text: e.name }), el('p', { class: 'text-sm text-muted', text: `${e.kind} · ${fmtBytes(e.sizeBytes)}` }))))) : el('p', { class: 'text-muted', text: 'Este caso todavía no tiene evidencia.' }),
      el('p', { class: 'text-sm text-muted', text: 'Ambos enfoques usan la evidencia que ya está en el caso; no se vuelve a subir ni se duplica.' }),
      ...notes.map((n) => el('p', { class: 'cmp-warn', role: 'note', text: n })));
  }

  // ------------------------------------------------------------------------------------------ experimento 01
  function teamPanel(team) {
    const s = team.state;
    const visuals = AGENTS.map((id) => character(id, { state: s === 'completed' || s === 'partial' ? 'done' : s === 'error' ? 'error' : s === 'running' ? 'working' : 'idle', size: 46 }));
    let evaluation;
    if (s === 'none') evaluation = emptySlot('Aún no hay una ejecución del equipo', 'Inicia la investigación desde Recorrido.', el('a', { href: `#/case/${caseId}`, class: 'btn btn-ghost !min-h-0 !px-4 !py-1.5', text: 'Ir a Recorrido' }));
    else if (s === 'running') evaluation = el('div', { class: 'cmp-empty', role: 'status' }, el('span', { class: 'cmp-spin', 'aria-hidden': 'true' }), el('p', { class: 'cmp-empty-t', text: 'Investigación en curso' }), el('p', { class: 'cmp-empty-d', text: 'Esta vista se actualiza sola al terminar.' }));
    else if (s === 'error') evaluation = el('div', { class: 'space-y-2' }, el('p', { class: 'text-lg font-bold text-bad', role: 'alert', text: 'La investigación terminó con error.' }),
      team.errors && team.errors.length ? el('details', { class: 'text-sm' }, el('summary', { class: 'cursor-pointer font-semibold', text: 'Detalle técnico' }), el('p', { class: 'mt-1 break-words font-mono', text: team.errors[0] })) : null);
    else {
      // Lo primero que se ve es lo que el equipo comprobó (sujeto, estado y fuente); el texto redactado por el modelo queda como detalle.
      const facts = verifiedFacts(ui.report.findings, team.run);
      evaluation = el('div', { class: 'space-y-2' }, el('div', { class: 'cmp-risk' }, riskChip(team.risk), s === 'partial' ? el('span', { class: 'chip chip-warn', text: 'parcial' }) : null),
        facts.checked.length
          ? el('ul', { class: 'space-y-1', 'aria-label': 'Lo que el equipo comprobó' }, facts.checked.slice(0, 3).map((f) => el('li', { class: 'flex flex-wrap items-center gap-2 text-sm' },
            statusChip(f.status), el('span', { class: 'text-muted', text: `${CLAIM_TYPES[f.claimType] || f.claimType}:` }), el('span', { class: 'break-words font-semibold', text: f.subject }), f.source ? el('span', { class: 'text-muted', text: `· ${f.source}` }) : null)))
          : null,
        facts.checked.length > 3 ? el('p', { class: 'text-sm text-muted', text: `y ${facts.checked.length - 3} más en «Qué comprobó cada enfoque»` }) : null,
        team.assessment ? el('details', { class: 'text-sm' }, el('summary', { class: 'cursor-pointer font-semibold', text: 'Valoración redactada por el modelo' }), el('p', { class: 'cmp-just mt-1', text: team.assessment })) : null);
    }
    const has = s === 'completed' || s === 'partial';
    return panel({
      kind: 'team', title: 'Equipo Rastro', sub: AGENTS.map((id) => displayName(id)).join(' · '), visuals, status: TEAM_STATUS[s], evaluation,
      time: has ? fmtMs(team.durationMs) : '—', audit: has ? (team.config && team.config.audit === false ? 'Sin auditor' : auditText(team.verdict, team.rounds)) : '—',
      counters: [['Fuentes de contraste', has ? team.sources : '—'], ['Pasos Java', has ? team.steps : '—'], ['Hallazgos verificados', has ? team.findings : '—']],
      caption: has && team.run ? `${configLabel(team.run)}. Actividad registrada; no mide la calidad del resultado.` : 'Actividad registrada; no mide la calidad del resultado.', caps: ['Investigador con Gemma', 'Herramientas Java', team.config && team.config.audit === false ? 'Sin auditor' : 'Auditor Argos (A2A)'],
      footer: teamFooter(s) });
  }

  /** Acciones del equipo: los niveles 2 y 3 de la comparacion se ejecutan sobre la misma evidencia. */
  function teamFooter(s) {
    const blocked = s === 'running' || ui.teamStarting || ui.soloBusy || (ui.report.evidences || []).length === 0;   // dos cargas a la vez falsearian los tiempos
    return el('div', { class: 'space-y-1.5' },
      ui.teamError ? el('p', { class: 'text-sm font-semibold text-bad', role: 'alert', text: ui.teamError }) : null,
      el('div', { class: 'flex flex-wrap gap-2' },
        el('button', { type: 'button', class: 'btn btn-ghost !min-h-0 !px-4 !py-2', disabled: blocked || null, title: 'Solo el investigador con herramientas Java; sin auditoría externa', onclick: () => runTeam({ auditoria: false }) }, 'Ejecutar sin auditor'),
        el('button', { type: 'button', class: 'btn btn-primary !min-h-0 !px-4 !py-2', disabled: blocked || null, title: 'El investigador y la auditoría de Argos por A2A', onclick: () => runTeam({ auditoria: true }) }, 'Ejecutar con Argos (A2A)')));
  }

  function soloPanel(ss) {
    const solo = ui.solo;
    const visuals = el('span', { class: 'cmp-gemma' }, icon('bolt', 'h-7 w-7'));
    let evaluation;
    if (ss === 'running') {
      evaluation = el('div', { class: 'cmp-empty', role: 'status' }, el('span', { class: 'cmp-spin', 'aria-hidden': 'true' }),
        el('p', { class: 'cmp-empty-t' }, 'Gemma está analizando… ', el('span', { id: 'solo-elapsed', class: 'font-mono', text: '0 s' })),
        el('p', { class: 'cmp-empty-d', text: 'Una sola llamada en CPU; el tiempo es el transcurrido real.' }));
    } else if (ss === 'completed') {
      evaluation = el('div', { class: 'space-y-2' }, el('div', { class: 'cmp-risk' }, riskChip(solo.risk)), el('p', { class: 'cmp-just', text: solo.summary }),
        solo.reasons.length ? el('ul', { class: 'list-disc pl-5 text-sm' }, solo.reasons.slice(0, 2).map((r) => el('li', { text: r }))) : null);
    } else if (ss === 'insufficient') evaluation = emptySlot('Datos insuficientes', 'El caso no tiene evidencia que analizar.');
    else if (ss === 'blocked') evaluation = emptySlot('Aún no se ha ejecutado este análisis', 'Hay una investigación en curso; espera a que termine para no falsear los tiempos.');
    else evaluation = emptySlot('Aún no se ha ejecutado este análisis', 'Pasa la misma evidencia por una sola llamada a Gemma.');
    const done = ss === 'completed';
    const label = ss === 'error' ? 'Reintentar' : done ? 'Volver a analizar' : 'Analizar con una IA sola';
    const footer = el('div', { class: 'space-y-1.5' },
      ss === 'error' || ui.soloError ? el('p', { class: 'text-sm font-semibold text-bad', role: 'alert', text: ui.soloError || 'No se pudo completar el análisis.' }) : null,
      el('button', { type: 'button', class: 'btn btn-primary !min-h-0 !px-5 !py-2', disabled: (ss === 'running' || ss === 'insufficient' || ss === 'blocked') || null, onclick: runSolo }, label));
    return panel({
      kind: 'solo', title: 'Gemma sola', sub: done ? `${solo.model} · una sola llamada` : 'Un modelo, una llamada', visuals, status: SOLO_STATUS[ss], evaluation,
      time: done ? fmtMs(solo.durationMs) : '—', audit: done ? 'No disponible' : '—',
      counters: [['Fuentes de contraste', done ? 0 : '—'], ['Pasos Java', done ? 0 : '—'], ['Hallazgos verificados', done ? 'no aplica' : '—']],
      caption: 'Sin fuentes ni herramientas por diseño: no es una falla del modelo.', caps: ['Solo el modelo', 'Sin herramientas externas', 'Sin auditoría'],
      footer });
  }

  /**
   * Que comprobó cada enfoque. El equipo: hallazgos con la fuente concreta que los respalda. Gemma sola: lo que afirma, que no se contrastó
   * con ninguna fuente. Sin ganador: que se cite una fuente no prueba mayor acierto (las fuentes son datos locales de demostracion).
   */
  function checkedBlock(team, ss) {
    if (!(team.state === 'completed' || team.state === 'partial')) return null;
    const facts = verifiedFacts(ui.report.findings, team.run);
    const solo = ui.solo;
    const teamSide = el('article', { class: 'cmp-panel', 'data-kind': 'team', 'aria-label': 'Lo que comprobó el equipo' },
      el('h4', { class: 'cmp-sub-title', text: `Equipo Rastro · comprobó (${facts.checked.length})` }),
      facts.checked.length
        ? el('ul', { class: 'space-y-3' }, facts.checked.map((f) => el('li', { class: 'space-y-1' },
          el('div', { class: 'flex flex-wrap items-center gap-2 text-sm' }, statusChip(f.status), el('span', { class: 'text-muted', text: `${CLAIM_TYPES[f.claimType] || f.claimType}:` }), el('span', { class: 'break-words font-semibold', text: f.subject })),
          f.source ? el('p', { class: 'text-sm text-muted', text: `Fuente: ${f.source}${f.sourceDetail ? ` — ${f.sourceDetail}` : ''}` }) : null,
          f.text ? el('p', { class: 'text-sm', text: f.text }) : null)))
        : el('p', { class: 'text-sm text-muted', text: 'Ningún enlace, remitente ni organización pudo contrastarse con una fuente.' }),
      facts.unverified.length ? el('div', { class: 'space-y-1' }, el('p', { class: 'text-sm font-bold', text: `No pudo verificar (${facts.unverified.length})` }),
        el('ul', { class: 'list-disc pl-5 text-sm' }, facts.unverified.map((u) => el('li', { class: 'break-words', text: u.subject })))) : null,
      facts.signals ? el('p', { class: 'text-sm text-muted', text: `Además, ${facts.signals} señal${facts.signals === 1 ? '' : 'es'} del texto evaluada${facts.signals === 1 ? '' : 's'} por reglas locales (no es una verificación externa).` }) : null);
    const soloSide = el('article', { class: 'cmp-panel', 'data-kind': 'solo', 'aria-label': 'Lo que afirma Gemma sola' },
      el('h4', { class: 'cmp-sub-title', text: 'Gemma sola · afirma sin comprobar' }),
      ss === 'completed'
        ? el('div', { class: 'space-y-2' },
          el('ul', { class: 'list-disc pl-5 text-sm' }, [solo.summary, ...(solo.reasons || [])].filter(Boolean).map((r) => el('li', { class: 'break-words', text: r }))),
          el('p', { class: 'text-sm text-muted', text: 'Ninguna de estas afirmaciones se contrastó con una fuente. Pueden ser correctas, pero no se pueden verificar.' }))
        : el('p', { class: 'text-sm text-muted', text: 'Ejecuta «Analizar con una IA sola» para ver qué afirma el modelo con la misma evidencia.' }));
    return el('section', { class: 'space-y-3', 'aria-label': 'Qué comprobó cada enfoque' },
      el('h4', { class: 'cmp-sub-title', text: 'Qué comprobó cada enfoque' }),
      el('div', { class: 'cmp-panels' }, teamSide, soloSide),
      el('p', { class: 'cmp-note', text: 'Que el equipo cite una fuente no prueba que acierte más: las fuentes son datos locales de demostración. Lo que permite es comprobar cada afirmación, y saber cuáles no pudo verificar.' }));
  }

  function approachesTable(team, solo) {
    const c = compareApproaches(team, solo);
    if (!c) return null;
    const row = (label, t, s, differs) => el('tr', { 'data-diff': String(!!differs) }, el('th', { scope: 'row', text: label }), el('td', {}, t), el('td', {}, s));
    const fastTag = (who) => (c.faster === who ? [' ', el('span', { class: 'cmp-tag', text: 'más rápido' })] : null);
    const group = (text) => el('tr', { class: 'cmp-group' }, el('th', { scope: 'colgroup', colspan: '3', text }));
    const limits = team.limitations && team.limitations.length ? el('ul', { class: 'cmp-list' }, team.limitations.slice(0, 3).map((x) => el('li', { text: x }))) : el('span', { class: 'text-muted', text: 'No registradas' });
    const soloLimits = el('ul', { class: 'cmp-list' }, [el('li', { text: 'No consultó fuentes: lo que afirma no se verificó.' }), el('li', { text: 'No pasó por auditoría.' })]);
    const concl = c.riskMatch ? `Ambos enfoques coinciden en la evaluación: ${team.risk}.` : `El equipo concluyó ${team.risk} y Gemma sola concluyó ${solo.risk}.`;
    return el('section', { class: 'space-y-3', 'aria-label': '¿Qué cambió entre los enfoques?' },
      el('h4', { class: 'cmp-sub-title', text: '¿Qué cambió entre los enfoques?' }),
      el('p', { class: 'cmp-insight', role: 'status', text: concl }),
      c.sameInput === 'different' ? el('p', { class: 'cmp-warn', text: 'Ojo: analizaron evidencias distintas; las diferencias no son atribuibles solo al método.' }) : null,
      el('div', { class: 'cmp-table-wrap' }, el('table', { class: 'cmp-table' },
        el('caption', { class: 'sr-only', text: 'Diferencias entre el equipo Rastro y Gemma sola' }),
        el('thead', {}, el('tr', {}, el('th', { scope: 'col', text: 'Aspecto' }), el('th', { scope: 'col', text: 'Equipo Rastro' }), el('th', { scope: 'col', text: 'Gemma sola' }))),
        el('tbody', {},
          group('Resultado'),
          row('Evaluación de riesgo', riskChip(team.risk), riskChip(solo.risk), !c.riskMatch),
          row('Duración total', el('span', {}, fmtMs(team.durationMs), fastTag('team')), el('span', {}, fmtMs(solo.durationMs), fastTag('solo')), c.faster != null),
          group('Capacidades (difieren por diseño)'),
          row('Fuentes de contraste consultadas (locales de demostración)', String(team.sources), 'Ninguna', false),
          row('Herramientas ejecutadas', String(team.steps), 'Ninguna', false),
          row('Hallazgos identificados', String(team.findings), 'No estructura hallazgos', false),
          row('Disponibilidad de auditoría', auditText(team.verdict, team.rounds), 'No disponible', false),
          row('Limitaciones del resultado', limits, soloLimits, false)))),
      el('p', { class: 'cmp-note', text: 'Una diferencia puede deberse a las fuentes y herramientas, no a que haya varios agentes. Esta comparación no prueba por sí sola que un equipo multiagente sea mejor que un solo agente con las mismas herramientas.' }));
  }

  function experiment1(team) {
    const ss = soloState({ busy: ui.soloBusy, solo: ui.solo, error: ui.soloError, hasEvidence: (ui.report.evidences || []).length > 0, caseRunning: ui.report.caseFile.status === 'INVESTIGATING' });
    return el('section', { class: 'cmp-exp space-y-4', 'aria-label': 'Experimento 01: equipo de agentes frente a una IA sola' },
      expHeader('01', 'Equipo de agentes vs. una IA sola', '¿Qué cambia cuando varios agentes colaboran para investigar una misma evidencia?'),
      el('p', { class: 'cmp-condition', role: 'note' }, el('strong', { text: 'Condiciones: ' }), 'Gemma sola analiza la evidencia sin herramientas externas ni auditoría. Rastro utiliza agentes especializados y verificaciones Java.'),
      el('div', { class: 'cmp-panels' }, teamPanel(team), soloPanel(ss)),
      checkedBlock(team, ss),
      ss === 'completed' ? approachesTable(team, ui.solo) : null);
  }

  // ------------------------------------------------------------------------------------------ experimento 02
  function picker(label, value, onPick, done) {
    return el('label', { class: 'text-sm font-semibold' }, `${label} `,
      el('select', { class: 'input !w-auto !py-1.5', onchange: (e) => onPick(e.target.value) },
        done.map((r) => el('option', { value: r.id, selected: r.id === value || null, text: `Ejecución ${r.index} · ${r.risk || r.status}` }))));
  }

  function runCard(r, tag) {
    const st = r.status === 'FAILED' ? { label: 'Con error', cls: 'chip-bad' } : r.status === 'PARTIAL' ? { label: 'Parcial', cls: 'chip-warn' } : { label: 'Completado', cls: 'chip-ok' };
    return el('article', { class: 'cmp-panel cmp-run', 'aria-label': `${tag}: ejecución ${r.index}` },
      el('div', { class: 'cmp-panel-head' }, el('div', { class: 'min-w-0 flex-1' }, el('p', { class: 'cmp-kicker', text: `${tag} · Ejecución ${r.index}` }), el('p', { class: 'text-sm text-muted', text: fmtDateTime(r.startedAt) })), el('span', { class: `chip ${st.cls}`, text: st.label })),
      el('div', { class: 'cmp-risk' }, riskChip(r.risk), el('span', { class: 'text-sm font-semibold', text: auditText(r.verdict, r.rounds) })),
      el('p', { class: 'text-sm font-semibold', text: configLabel(r) }),
      el('dl', { class: 'cmp-key' }, metric('Duración', fmtMs(r.durationMs), { big: true }), metric('Hallazgos vigentes', r.findings.length)),
      el('dl', { class: 'cmp-counters' }, metric('Herramientas ejecutadas', r.steps), metric('Pasos propuestos por Gemma', r.modelSteps), metric('Intervenciones de Java (GUARD)', r.guard)),
      el('p', { class: 'text-sm text-muted', text: `Evidencia: ${r.evidence || 'no registrada'}${r.reaudit ? ' · reauditoría: audita el expediente de la ejecución anterior' : ''}` }));
  }

  function runsTable(a, b, d) {
    const row = (label, va, vb, change, differs) => el('tr', { 'data-diff': String(!!differs) }, el('th', { scope: 'row', text: label }), el('td', {}, va), el('td', {}, vb), el('td', { class: 'font-mono font-bold', text: change }));
    const auditSame = d.sameVerdict && d.roundsDelta === 0;
    return el('div', { class: 'cmp-table-wrap' }, el('table', { class: 'cmp-table' },
      el('caption', { class: 'sr-only', text: 'Diferencias entre las dos ejecuciones' }),
      el('thead', {}, el('tr', {}, el('th', { scope: 'col', text: 'Aspecto' }), el('th', { scope: 'col', text: `A · Ejecución ${a.index}` }), el('th', { scope: 'col', text: `B · Ejecución ${b.index}` }), el('th', { scope: 'col', text: 'Cambio' }))),
      el('tbody', {},
        row('Configuración', configLabel(a), configLabel(b), d.sameConfig ? 'igual' : 'distinta', !d.sameConfig),
        row('Auditor externo (A2A)', a.auditor || (a.config.audit === false ? 'No' : '—'), b.auditor || (b.config.audit === false ? 'No' : '—'), a.auditor === b.auditor ? 'igual' : 'cambió', a.auditor !== b.auditor),
        row('Evaluación', riskChip(a.risk), riskChip(b.risk), d.sameRisk ? 'igual' : 'cambió', !d.sameRisk),
        row('Auditoría', auditText(a.verdict, a.rounds), auditText(b.verdict, b.rounds), auditSame ? 'igual' : 'cambió', !auditSame),
        row('Latencia', fmtMs(a.durationMs), fmtMs(b.durationMs), delta(d.durationDeltaMs, fmtMs), d.durationDeltaMs != null && d.durationDeltaMs !== 0),
        row('Hallazgos vigentes', String(a.findings.length), String(b.findings.length), `${d.common.length} coinciden · ${d.onlyA.length} solo A · ${d.onlyB.length} solo B`, d.onlyA.length + d.onlyB.length > 0),
        row('Pasos propuestos por Gemma', String(a.modelSteps), String(b.modelSteps), delta(d.modelStepsDelta), d.modelStepsDelta !== 0),
        row('Intervenciones de Java (GUARD)', String(a.guard), String(b.guard), delta(d.guardDelta), d.guardDelta !== 0),
        row('Repeticiones evitadas por Java', String(a.blocked), String(b.blocked), delta(d.blockedDelta), d.blockedDelta !== 0))));
  }

  function bars(a, b) {
    const max = Math.max(1, ...AGENTS.flatMap((id) => [a.agents[id].ms, b.agents[id].ms]));
    const row = (r, tag, id) => el('div', { class: 'cmp-bar-row' }, el('span', { class: 'w-8 text-sm font-bold text-muted', text: tag }),
      el('span', { class: 'cmp-bar-track' }, el('span', { class: 'cmp-bar', 'data-run': tag, style: `width:${Math.max(2, (r.agents[id].ms / max) * 100)}%` })),
      el('span', { class: 'w-40 text-right font-mono text-sm', text: `${fmtMs(r.agents[id].ms)} · ${r.agents[id].steps} pasos` }));
    return el('section', { class: 'space-y-2', 'aria-label': 'Tiempo por agente' }, el('h4', { class: 'cmp-sub-title', text: 'Tiempo trabajado por agente' }),
      ...AGENTS.map((id) => el('div', { class: 'space-y-1' }, el('p', { class: 'font-bold', text: displayName(id) }), row(a, 'A', id), row(b, 'B', id))));
  }

  function findingsDetails(d) {
    const list = (title, items) => el('div', {}, el('p', { class: 'mb-1 text-sm font-bold', text: `${title} (${items.length})` }),
      items.length ? el('ul', { class: 'space-y-1' }, items.map((f) => el('li', { class: 'flex flex-wrap items-center gap-2 text-sm' }, statusChip(f.status), el('span', { class: 'break-words', text: f.subject || '—' })))) : el('p', { class: 'text-sm text-muted', text: 'Ninguno.' }));
    return el('details', { class: 'cmp-det' }, el('summary', { text: 'Ver hallazgos de cada ejecución' }),
      el('div', { class: 'cmp-det-body' }, el('p', { class: 'text-xs text-muted', text: 'Se comparan por sujeto verificado y estado final.' }),
        el('div', { class: 'grid gap-4 md:grid-cols-3' }, list('En ambas', d.common), list('Solo en A', d.onlyA), list('Solo en B', d.onlyB))));
  }

  const COMPARABLE = {
    same: { cls: 'cmp-insight', text: 'Misma evidencia: las diferencias reflejan la variabilidad de ejecución del modelo. Se registra si hubo auditor y el perfil de fuentes, pero no la temperatura ni la versión del modelo, así que no se puede confirmar que la configuración fuera idéntica.' },
    'same-name': { cls: 'cmp-insight', text: 'Mismo nombre de archivo, pero cargados por separado: no se puede confirmar que la evidencia sea idéntica.' },
    different: { cls: 'cmp-warn', text: 'Evidencias distintas: sirve para ver cómo cambia el caso, pero la diferencia no puede atribuirse solo a la variabilidad del modelo.' },
    unknown: { cls: 'cmp-note', text: 'No se pudo determinar si ambas ejecuciones usaron la misma evidencia.' },
  };

  /** Sin al menos dos ejecuciones terminadas no hay nada que comparar: la seccion no se muestra (sin contenedores vacios). */
  function experiment2() {
    const done = ui.runsAll.filter((r) => r.status !== 'RUNNING');
    if (done.length < 2) return null;
    const running = ui.runsAll.some((r) => r.status === 'RUNNING');
    const node = el('section', { class: 'cmp-exp space-y-4', 'aria-label': 'Experimento 02: una ejecución contra otra' },
      expHeader('02', '¿Qué cambia entre ejecuciones?', '¿Qué tan consistentes son los resultados cuando repetimos una investigación?'));
    if (running) node.append(el('p', { class: 'cmp-note', role: 'status', text: 'Hay una ejecución en curso: se incluirá al terminar.' }));
    const a = done.find((r) => r.id === ui.a);
    const b = done.find((r) => r.id === ui.b);
    node.append(el('div', { class: 'flex flex-wrap items-center gap-3' }, picker('Ejecución A', ui.a, (v) => { ui.a = v; draw(); }, done), picker('Ejecución B', ui.b, (v) => { ui.b = v; draw(); }, done)));
    if (a.id === b.id) { node.append(el('p', { class: 'cmp-note', text: 'Elige dos ejecuciones distintas.' })); return node; }
    const d = diffRuns(a, b);
    const cmp = COMPARABLE[d.evidence];
    node.append(el('p', { class: cmp.cls, role: 'note', text: cmp.text }),
      el('div', { class: 'cmp-panels' }, runCard(a, 'A'), runCard(b, 'B')), runsTable(a, b, d), bars(a, b), findingsDetails(d));
    return node;
  }

  // ------------------------------------------------------------------------------------------ pagina
  function draw() {
    clear(view);
    if (ui.error && !ui.report) {
      view.append(el('div', { class: 'cmp-empty', role: 'alert' }, el('p', { class: 'cmp-empty-t', text: 'No se pudo cargar la comparación' }), el('p', { class: 'cmp-empty-d', text: ui.error }), el('a', { href: '#/', class: 'btn btn-ghost mt-3', text: 'Volver al inicio' })));
      return;
    }
    const team = teamState(ui.runsAll, ui.report.findings, ui.report.caseFile.status);
    view.append(
      caseHeader(caseId, ui.report.caseFile, 'compare'),
      el('header', { class: 'cmp-header' }, el('h2', { text: 'Comparar' }), el('p', { text: 'Dos experimentos con datos reales de este caso. Sus resultados no se mezclan.' })),
      evidenceBlock(team), experiment1(team), ...[experiment2()].filter(Boolean));
  }

  await load();
  return () => { clearInterval(ui.soloTimer); clearTimeout(ui.pollTimer); };
}
