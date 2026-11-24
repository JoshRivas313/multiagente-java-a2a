// Las cinco etapas de la demostracion. Cada renderizador recibe el estado visual derivado de eventos reales (vs) y,
// cuando lo necesita, el reporte del backend. Nada se inventa: lo que no hay se muestra como "esperando".
import { api } from '../api.js';
import { el, clear, icon, toast, confirmDialog, stateBox, statusChip, riskChip, RISK, VERDICT, STATUS, CLAIM_TYPES, fmtBytes } from '../ui.js';
import { renderDiagram } from '../visual/diagram.js';
import { agentPanel, chatFeed, liveNow } from '../visual/components.js';
import { buildDialogue } from '../visual/dialogue.js';
import { character, characterState, STATE, IDENTITY, displayName } from '../visual/agents.js';
import { shortName } from '../visual/prefs.js';
import { agentLine, keyFindings, liveFindings, highestRisk } from '../visual/narrative.js';
import { openEvidenceViewer, typeLabel } from './evidenceviewer.js';
import { groupClaims, groupFindings, severity } from '../visual/model.js';

export function createStages(ctx) {
  const { st, caseId } = ctx;
  /** Lineas de dialogo de una etapa, hasta el evento reproducido (repeticion) o todos los recibidos (en vivo). */
  const dialogue = (stage) => buildDialogue(st.events, st.replay ? st.replay.upTo : Infinity).filter((l) => l.stage === stage);
  const head = (n, title) => el('div', { class: 'mb-3' }, el('p', { class: 'kicker', text: `Etapa ${n} de 4` }), el('h2', { class: 'stage-title', text: title }));

  // ------------------------------------------------------------ etapa 1: evidencias del caso
  function buildEvidenceStage() {
    const input = el('input', { type: 'file', class: 'sr-only', id: 'demo-file', accept: '.png,.jpg,.jpeg,.pdf,.txt,image/png,image/jpeg,application/pdf,text/plain' });
    const formError = el('p', { class: 'hidden text-sm font-semibold text-bad', role: 'alert' });
    const fail = (msg) => { formError.textContent = msg; formError.classList.remove('hidden'); toast(msg, 'error'); };
    const okForm = () => formError.classList.add('hidden');
    const zone = el('div', { class: 'dropzone', 'data-active': 'false' }, icon('upload', 'mx-auto h-8 w-8 text-primary'),
      el('p', { class: 'mt-1 text-lg font-bold', text: 'Arrastra la captura o el documento' }),
      el('p', { class: 'text-sm text-muted', text: 'PNG, JPEG, PDF o texto · máx. 8 MB · una sola evidencia por investigación' }),
      el('label', { for: 'demo-file', class: 'btn btn-ghost mt-2 cursor-pointer' }, 'Elegir archivo'), input);
    const upload = async (files) => {
      okForm();
      if (files.length > 1) toast('Cada investigación admite una sola evidencia: se usó el primer archivo.', 'info');
      for (const f of files.slice(0, 1)) {
        try { await api.uploadFile(caseId, f); toast(`Evidencia agregada: ${f.name}`, 'ok'); } catch (e) { fail(`${f.name}: ${e.message}`); }
      }
      ctx.loadReport();
    };
    input.addEventListener('change', () => { upload([...input.files]); input.value = ''; });
    ['dragenter', 'dragover'].forEach((t) => zone.addEventListener(t, (e) => { e.preventDefault(); zone.dataset.active = 'true'; }));
    ['dragleave', 'drop'].forEach((t) => zone.addEventListener(t, (e) => { e.preventDefault(); zone.dataset.active = 'false'; }));
    zone.addEventListener('drop', (e) => upload([...e.dataTransfer.files]));

    const text = el('textarea', { class: 'field min-h-16', placeholder: 'O pega aquí el texto del mensaje sospechoso…', maxlength: '20000', 'aria-label': 'Texto del mensaje a investigar' });
    const addText = el('button', { type: 'button', class: 'btn btn-ghost', onclick: async () => {
      if (!text.value.trim()) { fail('Pega primero el texto del mensaje.'); return; }
      try { await api.addText(caseId, text.value); okForm(); text.value = ''; toast('Texto agregado.', 'ok'); ctx.loadReport(); } catch (e) { fail(e.message); }
    } }, 'Agregar texto');
    const demos = el('div', { class: 'flex flex-wrap items-center gap-2' });
    api.demoItems(caseId).then((items) => {
      st.demoItems = items;
      clear(demos).append(el('span', { class: 'kicker w-full', text: 'Ejemplos (datos ficticios de demostración)' }), ...items.map((d) =>
        el('button', { type: 'button', class: 'btn btn-ghost', title: d.description, onclick: async () => {
          try { await api.attachDemo(caseId, d.key); okForm(); toast(`Agregada: ${d.title}`, 'ok'); ctx.loadReport(); } catch (e) { fail(e.message); }
        } }, icon('file', 'h-4 w-4 text-primary'), d.title)));
      if (st.stage1) ctx.render();
    }).catch(() => {});
    const form = el('div', { class: 'grid gap-4 lg:grid-cols-2' }, zone, el('div', { class: 'space-y-2' }, text, el('div', { class: 'flex justify-end' }, addText), demos), el('div', { class: 'lg:col-span-2' }, formError));

    // cabecera: Lumen (personaje existente) acompana, la evidencia es la protagonista
    const lumenSlot = el('span', { class: 'shrink-0' });
    const subtitle = el('p', { class: 'stage-sub' });
    const header = el('div', { class: 'stage-head' }, el('div', { class: 'flex flex-col items-center gap-1' }, lumenSlot, el('span', { class: 'chip chip-info !py-0', text: displayName('visual-agent') })),
      el('span', { class: 'stage-head-sep', 'aria-hidden': 'true' }),
      el('div', {}, el('h2', { class: 'stage-title', text: 'Evidencia del caso' }), subtitle));

    const grid = el('ul', { class: 'ev-grid', 'aria-label': 'Evidencias del caso' });
    const count = el('p', { class: 'flex items-center gap-2 text-base font-semibold text-muted' });
    const toggle = el('button', { type: 'button', class: 'btn btn-ghost !px-5 !py-3 !text-base', 'aria-expanded': 'false', onclick: () => { st.showForm = !st.showForm; ctx.render(); } });
    const note = el('p', { class: 'text-sm text-muted', 'aria-live': 'polite' });
    const start = el('button', { type: 'button', class: 'btn btn-primary !px-8 !py-3 !text-lg', onclick: (e) => ctx.startInvestigation(e.currentTarget) });
    const formHolder = el('div', {});
    const root = el('div', { class: 'space-y-4' }, header, formHolder, grid,
      el('div', { class: 'ev-footer' }, count, el('div', { class: 'flex flex-wrap items-center justify-end gap-3' }, note, toggle, start)));

    /** Titulo y descripcion reales: del catalogo de ejemplos si el archivo viene de el; si no, el nombre y (texto) su contenido. */
    const describe = (e) => {
      const d = (st.demoItems || []).find((x) => x.fileName === e.name);
      return { title: d ? d.title : e.name, description: d ? d.description : (e.kind === 'TEXT' && e.textPreview ? e.textPreview : null) };
    };
    const statusChip = (e) => (e.extractionStatus === 'EXTRACTED' ? el('span', { class: 'chip chip-ok' }, icon('check', 'h-3.5 w-3.5'), 'Analizada')
      : e.extractionStatus === 'FAILED' ? el('span', { class: 'chip chip-bad' }, icon('cross', 'h-3.5 w-3.5'), 'No se pudo analizar')
        : el('span', { class: 'chip chip-muted' }, 'Pendiente'));
    const busy = () => Boolean((st.report && st.report.running) || st.pending);
    const remove = async (e, title) => {
      const ok = await confirmDialog({ title: 'Eliminar evidencia', message: `Se quitará «${title}» del caso y se borrará el archivo. Podrás subir otra evidencia y volver a investigar.` });
      if (!ok) return;
      try { await api.deleteEvidence(caseId, e.id); toast('Evidencia eliminada.', 'ok'); ctx.loadReport(); } catch (err) { toast(err.message, 'error'); }
    };
    const card = (e) => {
      const { title, description } = describe(e);
      const open = () => openEvidenceViewer(e, { title: title !== e.name ? title : null, description });
      const thumb = e.kind === 'IMAGE'
        ? el('img', { src: e.contentUrl, alt: `Vista previa de ${title}`, class: 'ev-img', loading: 'lazy' })
        : el('span', { class: 'ev-doc' }, icon('file', 'h-12 w-12'), el('span', { class: 'text-sm font-bold', text: typeLabel(e) }));
      const preview = el('button', { type: 'button', class: 'ev-thumb', 'aria-label': `Ver evidencia: ${title}`, onclick: open }, thumb);
      if (e.kind === 'IMAGE') thumb.addEventListener('error', () => preview.replaceChildren(el('span', { class: 'ev-doc', role: 'alert' }, icon('alert', 'h-10 w-10'), el('span', { class: 'text-sm font-semibold', text: 'No se pudo cargar la vista previa' }))));
      return el('li', { class: 'ev-card' }, preview,
        el('div', { class: 'ev-info' },
          el('h3', { class: 'text-xl font-extrabold leading-tight', text: title }),
          description ? el('p', { class: 'ev-desc', text: description }) : null,
          el('p', { class: 'flex items-center gap-2 text-sm text-muted' }, icon('file', 'h-4 w-4'), `${typeLabel(e)} · ${fmtBytes(e.sizeBytes)}`, title !== e.name ? el('span', { class: 'truncate', title: e.name, text: `· ${e.name}` }) : null),
          el('div', { class: 'mt-auto flex flex-wrap items-center gap-2' }, statusChip(e), el('button', { type: 'button', class: 'btn btn-ghost !min-h-0 !px-3 !py-2 !text-bad', 'aria-label': `Eliminar evidencia: ${title}`, disabled: busy() || null, title: busy() ? 'Espera a que termine la investigación' : null, onclick: () => remove(e, title) }, icon('cross', 'h-4 w-4'), 'Eliminar'))));
    };

    return {
      el: root,
      update(rs, vs) {
        const r = st.report;
        const ev = r.evidences;
        const existing = r.investigations.length > 0 || rs.started;
        const formVisible = ev.length === 0;                 // una sola evidencia por caso: el formulario solo existe mientras no hay ninguna
        subtitle.textContent = ev.length ? 'Revisa el archivo que se investigará. Para cambiarlo, elimínalo y sube otro.' : 'Sube una captura, un PDF o pega el texto. Cada investigación admite una sola evidencia.';
        clear(lumenSlot).append(character('visual-agent', { state: characterState(vs, 'visual-agent'), size: 72 }));
        clear(formHolder);
        if (formVisible) formHolder.append(form);
        grid.dataset.count = String(Math.min(ev.length, 3));
        clear(grid);
        if (!ev.length) grid.append(el('li', { class: 'ev-empty' }, stateBox('empty', 'Aún no hay evidencia', 'Sube una captura, pega el texto del mensaje o usa un ejemplo para empezar.')));
        ev.forEach((e) => grid.append(card(e)));

        const analyzed = ev.filter((e) => e.extractionStatus === 'EXTRACTED').length;
        const pending = ev.length - analyzed;
        clear(count).append(icon('file', 'h-5 w-5'), ev.length ? `${ev.length} evidencia${ev.length === 1 ? '' : 's'}${analyzed === ev.length ? ' analizada' + (ev.length === 1 ? '' : 's') : pending ? ` · ${pending} por analizar` : ''}` : 'Sin evidencias');
        toggle.style.display = 'none';

        // Una sola accion primaria. Todas ejecutan la misma operacion real del backend (investigar el caso con sus evidencias).
        const running = r.running || (rs.started && !rs.finished) || st.pending;
        const label = running ? 'Investigando…' : !existing ? 'Iniciar investigación' : pending > 0 ? 'Investigar evidencia' : 'Reanalizar caso';
        start.disabled = running || ev.length === 0;
        clear(start).append(icon('search', 'h-6 w-6'), label);
        note.textContent = st.pending && !rs.started ? 'Esperando la confirmación del backend…' : rs.started && !rs.finished ? 'Investigación en curso: sigue la etapa en vivo.' : '';
      },
    };
  }
  function stageEvidence(rs, vs) {
    if (!st.stage1) st.stage1 = buildEvidenceStage();
    st.stage1.update(rs, vs || rs);
    return st.stage1.el;
  }

  // ------------------------------------------------------------ etapa 2: visual
  function stageVisual(vs) {
    const r = st.report;
    const ev = r.evidences[0];
    const v = vs.agents['visual-agent'];
    const claimLabels = ev ? r.graph.edges.filter((e) => e.source === `ev:${ev.id}`).map((e) => r.graph.nodes.find((n) => n.id === e.target)).filter(Boolean).map((n) => n.label) : [];
    const scanning = v.status === 'working';
    const left = el('div', { class: `scan-wrap ${scanning ? 'scanning' : ''}` }, ev ? (ev.kind === 'IMAGE'
      ? el('img', { src: ev.contentUrl, alt: `Evidencia: ${ev.name}`, class: 'evidence-view w-full rounded-xl border border-line bg-surface2 object-contain' })
      : el('div', { class: 'evidence-view grid place-items-center rounded-xl border border-line bg-surface2 text-primary' }, el('div', { class: 'text-center' }, icon('file', 'mx-auto h-16 w-16'), el('p', { class: 'mt-2 text-sm', text: ev.name }))))
      : stateBox('empty', 'Sin evidencia'));
    const done = vs.extraction.done;
    let body;
    if (!done) {
      body = el('div', { class: 'space-y-2', 'aria-hidden': 'true' }, el('div', { class: 'skeleton h-8 w-full' }), el('div', { class: 'skeleton h-8 w-5/6' }), el('div', { class: 'skeleton h-8 w-2/3' }));
    } else {
      let i = 0;
      body = el('div', { class: 'grid content-start gap-x-3 gap-y-2 sm:grid-cols-2' }, groupClaims(claimLabels).map((g) => el('section', { 'aria-label': g.label },
        el('p', { class: 'kicker mb-1', text: `${g.label} (${g.items.length})` }),
        el('ul', { class: 'space-y-1.5' }, g.items.map((t) => {
          const key = `claim:${g.cat}:${t}`;
          const isNew = !st.revealed.has(key);
          st.revealed.add(key);
          const hot = g.cat === 'credentials' || g.cat === 'payment';
          const link = g.cat === 'url';
          return el('li', { class: `rounded-xl border px-3 py-2 ${hot ? 'claim-hot' : 'border-line bg-surface2'} ${isNew ? 'reveal' : ''}`, style: isNew ? `animation-delay:${(i++) * 60}ms` : null },
            hot ? el('span', { class: 'mr-2 chip chip-warn !py-0', text: 'Atención' }) : null,
            el('span', { class: `break-all ${link ? 'font-mono font-bold text-primary' : 'font-semibold'}`, text: t }));
        })))));
    }
    const lst = characterState(vs, 'visual-agent');
    const right = el('div', { class: 'space-y-3' },
      el('div', { class: 'flex items-start gap-3' }, character('visual-agent', { state: lst, size: 84 }),
        el('div', { class: 'chat-line min-w-0 flex-1', 'data-agent': 'visual-agent' }, el('div', { class: 'bubble' },
          el('span', { class: 'bubble-who', text: displayName('visual-agent') }),
          el('p', { class: 'bubble-text', 'aria-live': 'polite' }, lst === 'working' ? el('span', { class: 'typing-dots', 'aria-hidden': 'true' }, el('i'), el('i'), el('i')) : null,
            lst === 'working' ? ' Estoy leyendo la evidencia…' : lst === 'receiving' ? 'Recibí la tarea.' : lst === 'error' ? 'No pude completar la extracción.' : done ? (dialogue(2).filter((l) => l.who === 'visual-agent').map((l) => l.text).pop() || 'Terminé la extracción.') : 'Espero una evidencia.')))),
      body);
    return el('div', { class: 'space-y-3' }, head(2, 'Análisis visual'), el('div', { class: 'grid gap-6 lg:grid-cols-[1.25fr_1fr]' }, left, right));
  }

  // ------------------------------------------------------------ etapa 3: A2A
  function diagram(vs) {
    const focus = st.focusAgent || vs.activeAgent || 'investigator-agent';
    const sig = JSON.stringify([Object.values(vs.agents).map((a) => [a.status, a.round, a.lastAction && a.lastAction.n, a.calls.length]), vs.edges.length, vs.finished, vs.extraction.claims, vs.requests.length, vs.findings.size, vs.agents['investigator-agent'].calls.length, vs.agents['auditor-agent'].calls.length, focus]);
    if (st.diagramEl && st.diagramSig === sig) return st.diagramEl;
    st.diagramSig = sig;
    st.diagramEl = renderDiagram(vs, { compact: true, focus, onFocus: (id) => { st.focusAgent = st.focusAgent === id ? null : id; st.diagramSig = null; ctx.render(); } });
    return st.diagramEl;
  }

  function stageInvestigation(vs) {
    const focus = st.focusAgent;
    const summary = keyFindings(vs).filter((k) => k.title === 'Contradicción' || /^(Auditoría|Falta evidencia)/.test(k.title));
    const live = liveFindings(vs, st.report.history || []);
    const risk = highestRisk(vs);
    const ICON = { warn: 'alert', bad: 'cross', info: 'search', ok: 'check' };
    const counts = {};
    live.forEach((f) => { counts[f.status] = (counts[f.status] || 0) + 1; });
    const line = [counts.REFUTED && `${counts.REFUTED} refutada${counts.REFUTED === 1 ? '' : 's'}`, counts.SUSPICIOUS && `${counts.SUSPICIOUS} sospechosa${counts.SUSPICIOUS === 1 ? '' : 's'}`, counts.UNVERIFIABLE && `${counts.UNVERIFIABLE} sin evidencia suficiente`, counts.CONFIRMED && `${counts.CONFIRMED} confirmada${counts.CONFIRMED === 1 ? '' : 's'}`].filter(Boolean).join(' · ');
    const findingsPanel = el('section', { class: 'panel' },
      el('div', { class: 'flex flex-wrap items-center justify-between gap-2' }, el('h3', { class: 'panel-title !mb-0', text: 'Hallazgos clave' }),
        risk ? el('span', { class: `chip ${risk === 'HIGH' ? 'chip-bad' : risk === 'MEDIUM' ? 'chip-warn' : 'chip-ok'}`, title: 'Riesgo más alto detectado hasta ahora; el riesgo global se conoce al terminar', text: `Riesgo más alto: ${{ HIGH: 'alto', MEDIUM: 'medio', LOW: 'bajo' }[risk]}` }) : null),
      line ? el('p', { class: 'mt-1 text-sm text-muted', text: line }) : null,
      summary.length ? el('ul', { class: 'mt-2 space-y-2' }, summary.map((k) => el('li', { class: `kf-item kf-${k.tone}` }, icon(ICON[k.tone], 'h-6 w-6 shrink-0'),
        el('div', { class: 'min-w-0' }, el('p', { class: 'text-lg font-extrabold leading-tight', text: k.title }), el('p', { class: 'break-words text-sm', text: k.text })))) ) : null,
      live.length ? el('ul', { class: 'live-findings' }, live.map((f) => {
        const key = `lf:${f.claimId}:${f.status}`;
        const isNew = !st.revealed.has(key);
        st.revealed.add(key);
        return el('li', { class: `lf-item ${isNew ? 'reveal' : ''}` }, statusChip(f.status), riskChip(f.risk),
          el('span', { class: 'min-w-0 flex-1 break-words font-semibold', text: CLAIM_TYPES[f.title] || f.title }),
          f.sources.length ? el('span', { class: 'lf-src', title: f.sources.join(' · '), text: f.sources[0] + (f.sources.length > 1 ? ` +${f.sources.length - 1}` : '') }) : null,
          f.round > 1 ? el('span', { class: 'chip chip-info !py-0', text: `R${f.round}` }) : null);
      })) : el('p', { class: 'mt-2 text-base text-muted', text: `Los hallazgos aparecerán a medida que ${shortName('investigator-agent')} los verifique.` }));
    const detailPanel = focus ? el('section', { class: 'panel', 'aria-live': 'polite' },
      el('div', { class: 'flex items-center justify-between gap-2' }, el('h3', { class: 'panel-title !mb-0', text: 'Detalle del agente' }),
        el('button', { type: 'button', class: 'btn btn-ghost !min-h-0 !px-3 !py-1', onclick: () => { st.focusAgent = null; st.diagramSig = null; ctx.render(); } }, 'Volver a hallazgos')),
      el('a', { href: `#/agent/${focus}`, class: 'team-link mt-2 inline-block' }, `Ver ficha de ${displayName(focus)} →`),
      el('div', { class: 'mt-3' }, agentPanel(vs, focus, { compact: true, tasks: st.replay ? null : st.report.tasks, open: st.stepsOpen, onToggle: (o) => { st.stepsOpen = o; } }))) : null;
    const showTools = st.showTools === true;      // los pasos Java quedan ocultos por defecto: la conversacion es la protagonista
    const lines = buildDialogue(st.events, st.replay ? st.replay.upTo : Infinity).filter((l) => l.stage !== 5 && (showTools || l.kind !== 'tool'));
    const toolsToggle = el('button', { type: 'button', class: 'btn btn-ghost !min-h-0 !px-3 !py-1', 'aria-pressed': String(showTools), title: 'Muestra u oculta los pasos de herramientas Java dentro de la conversación',
      onclick: () => { st.showTools = !showTools; ctx.render(); } }, showTools ? 'Ocultar pasos Java' : 'Mostrar pasos Java');
    return el('div', { class: 'space-y-3' }, head(3, 'Investigación A2A'),
      el('section', { class: 'panel' }, el('h3', { class: 'panel-title', text: 'Equipo de agentes' }), diagram(vs)),
      el('div', { class: 'grid gap-3 lg:grid-cols-[1.75fr_1fr]' },
        el('section', { class: 'panel' },
          el('div', { class: 'mb-2 flex flex-wrap items-center justify-between gap-2' }, el('h3', { class: 'panel-title !mb-0', text: 'Conversación de los agentes' }), toolsToggle),
          liveNow(vs, { replay: Boolean(st.replay) }),
          chatFeed(lines, vs, st, { typingFor: [] })),
        detailPanel || findingsPanel));
  }

  // ------------------------------------------------------------ etapa 4: resultado
  const VERDICT_TEXT = {
    HIGH: 'Es muy probable que se trate de un intento de engaño.',
    MEDIUM: 'Hay señales sospechosas, pero no son concluyentes.',
    LOW: 'Con las fuentes consultadas no se encontraron señales de engaño.',
    UNKNOWN: 'No hay evidencia suficiente para concluir.',
  };

  function stageResult(vs) {
    const r = st.report;
    const inv = r.latest;
    const ready = Boolean(vs.finished && inv && inv.status !== 'RUNNING');
    if (!ready) {
      return el('div', { class: 'space-y-3' }, head(4, 'Resultado'),
        stateBox('empty', vs.finished ? 'Consolidando el resultado…' : 'La conclusión aparecerá cuando los agentes terminen', 'No se muestra ninguna conclusión antes de la confirmación real del backend.'));
    }
    const risk = RISK[inv.overallRisk] || RISK.UNKNOWN;
    const tone = inv.overallRisk === 'HIGH' ? 'border-bad text-bad bg-bad/5' : inv.overallRisk === 'MEDIUM' ? 'border-warn text-warn bg-warn/5' : inv.overallRisk === 'LOW' ? 'border-ok text-ok bg-ok/5' : 'border-line text-muted';
    const word = { HIGH: 'ALTO', MEDIUM: 'MEDIO', LOW: 'BAJO', UNKNOWN: 'SIN DETERMINAR' }[inv.overallRisk] || inv.overallRisk;
    const partial = inv.status !== 'COMPLETED';
    const groups = groupFindings(r.findings);
    const top = groups.slice(0, 3);
    const ev = r.evidences[0];
    const sources = [...new Set(r.findings.flatMap((f) => f.sources.map((s) => s.name.split(' (')[0])))];
    const det = (title, content) => el('details', { class: 'rounded-xl border border-line p-3 text-sm' }, el('summary', { class: 'cursor-pointer font-semibold', text: title }), content);
    const list = (items) => el('ul', { class: 'mt-1 list-disc space-y-1 pl-5 text-muted' }, items.map((m) => el('li', { text: m })));

    // 1) evidencia investigada + veredicto en lenguaje llano
    const thumb = ev ? el('button', { type: 'button', class: 'ev-thumb result-thumb', 'aria-label': 'Ver la evidencia investigada', onclick: () => openEvidenceViewer(ev, {}) },
      ev.kind === 'IMAGE' ? el('img', { src: ev.contentUrl, alt: 'Evidencia investigada', class: 'ev-img' }) : el('span', { class: 'ev-doc' }, icon('file', 'h-12 w-12'), el('span', { class: 'text-sm font-bold', text: typeLabel(ev) }))) : null;
    const verdict = el('div', { class: `big-risk reveal ${tone}`, role: 'status' },
      el('p', { class: 'big-risk-label', text: 'Riesgo estimado' }), el('p', { class: 'big-risk-value', text: word }),
      el('p', { class: 'mt-1 text-lg font-semibold text-ink', text: partial ? `Resultado ${inv.status === 'PARTIAL' ? 'parcial' : 'con errores'}: ${(inv.errors && inv.errors[0]) || 'un agente no completó su tarea'}.` : VERDICT_TEXT[inv.overallRisk] || VERDICT_TEXT.UNKNOWN }),
      el('p', { class: 'mt-1 inline-flex items-center gap-2 text-base text-ink' }, character('auditor-agent', { state: characterState(vs, 'auditor-agent'), size: 32 }),
        el('span', { text: `${inv.verdict ? VERDICT[inv.verdict] : risk.label} · ${inv.rounds} ronda${inv.rounds === 1 ? '' : 's'}` })),
      el('p', { class: 'mt-1 text-sm text-muted', text: 'Indicio verificable, no una determinación legal de fraude.' }));

    // 2) señales de alerta (con el agente que las encontro) y que hacer
    const signals = el('section', { class: 'panel', 'aria-label': 'Señales de alerta' }, el('h3', { class: 'panel-title', text: 'Señales de alerta' }),
      top.length ? el('ul', { class: 'space-y-2' }, top.map((g, i) => el('li', { class: 'signal reveal', style: `animation-delay:${i * 90}ms` },
        IDENTITY[g.top.agent] ? character(g.top.agent, { state: 'idle', size: 40 }) : null,
        el('div', { class: 'min-w-0 flex-1' }, el('div', { class: 'flex flex-wrap items-center gap-1.5' }, statusChip(g.status), riskChip(g.risk), el('span', { class: 'break-words text-lg font-bold', text: g.title })),
          el('p', { class: 'line-clamp-2 text-base text-muted', text: g.explanation }),
          el('a', { class: 'text-sm text-primary underline', href: `#/case/${caseId}/finding/${g.top.id}`, text: g.items.length > 1 ? `Ver evidencia (${g.items.length} hallazgos relacionados)` : 'Ver evidencia y verificaciones' }))))) : el('p', { class: 'text-base text-muted', text: 'No hay hallazgos que mostrar.' }));
    const actions = el('section', { class: 'panel', 'aria-label': 'Qué hacer' }, el('h3', { class: 'panel-title', text: 'Qué hacer' }),
      r.recommendations.length ? el('ul', { class: 'space-y-2' }, r.recommendations.slice(0, 3).map((m) => el('li', { class: 'action-item' }, icon('check', 'h-6 w-6 shrink-0 text-ok'), el('span', { class: 'text-base font-semibold', text: m }))))
        : el('p', { class: 'text-base text-muted', text: 'Sin recomendaciones registradas.' }));

    return el('div', { class: 'space-y-3' }, head(4, 'Resultado'),
      el('div', { class: `result-top ${thumb ? '' : 'result-top-single'}` }, thumb, verdict),
      el('div', { class: 'grid gap-3 lg:grid-cols-[1.4fr_1fr]' }, signals, actions),
      story(vs, inv, groups, word),
      el('div', { class: 'result-more space-y-2' },
        r.recommendations.length > 3 ? det(`Más recomendaciones (${r.recommendations.length - 3})`, list(r.recommendations.slice(3))) : null,
        inv.assessment ? det('Valoración del auditor', el('p', { class: 'mt-1 text-muted', text: inv.assessment })) : null,
        r.contradictions.length ? det(`Contradicciones (${r.contradictions.length})`, el('ul', { class: 'mt-1 space-y-1' }, r.contradictions.map((k) => el('li', {}, el('span', { class: `chip !py-0 mr-2 ${k.resolved ? 'chip-ok' : 'chip-bad'}`, text: k.resolved ? 'Resuelta' : 'Sin resolver' }), k.description)))) : null,
        r.changes.length ? det(`Qué cambió y por qué (${r.changes.length})`, list(r.changes)) : null,
        inv.limitations && inv.limitations.length ? det('Limitaciones e incertidumbre', list(inv.limitations)) : null,
        sources.length ? det(`Fuentes consultadas (${sources.length})`, list(sources)) : null,
        r.findings.length ? det(`Todos los hallazgos (${r.findings.length})`, el('ul', { class: 'mt-1 space-y-1' }, r.findings.map((f) => el('li', { class: 'flex flex-wrap items-center gap-2' }, statusChip(f.status), riskChip(f.risk),
          el('span', { class: 'chip chip-muted !py-0', text: CLAIM_TYPES[f.claimType] || f.claimType }), el('a', { class: 'min-w-0 break-words text-primary underline', href: `#/case/${caseId}/finding/${f.id}`, text: f.claim }))))) : null),
      el('div', { class: 'result-more flex justify-end' }, el('button', { type: 'button', class: 'btn btn-ghost', onclick: () => { st.selected = 1; ctx.render(); } }, 'Cambiar la evidencia y volver a investigar')));
  }

  /** Cada agente resume lo suyo con su voz; las cifras salen del reporte (nada se redacta con Gemma). */
  function story(vs, inv, groups, word) {
    const r = st.report;
    const claims = groupClaims(r.graph.nodes.filter((n) => n.type === 'claim').map((n) => n.label));
    const row = (id, who, text) => el('li', { class: 'story-row', 'data-agent': id }, character(id, { state: 'idle', size: 44 }),
      el('div', { class: 'min-w-0' }, el('p', { class: 'text-sm font-extrabold tracking-wide', text: who }), el('p', { class: 'text-base', text })));
    const lumen = claims.length ? claims.map((g) => `${g.label.toLowerCase()}${g.items.length > 1 ? ` (${g.items.length})` : ''}`).join(' · ') : 'ningún elemento';
    const nexo = groups.slice(0, 4).map((g) => `${g.title}: ${(STATUS[g.status] || { label: g.status }).label.toLowerCase()}`).join(' · ') || 'sin hallazgos';
    const argos = `${inv.verdict ? VERDICT[inv.verdict] : 'Sin veredicto de auditoría'} en ${inv.rounds} ronda${inv.rounds === 1 ? '' : 's'}: riesgo ${word.toLowerCase()}.`;
    return el('section', { class: 'panel', 'aria-label': '¿Qué pasó?' }, el('h3', { class: 'panel-title', text: '¿Qué pasó?' }),
      el('ul', { class: 'grid gap-3 lg:grid-cols-3' }, row('visual-agent', `${displayName('visual-agent')} vio`, lumen), row('investigator-agent', `${displayName('investigator-agent')} comprobó`, nexo), row('auditor-agent', `${displayName('auditor-agent')} concluyó`, argos)));
  }

  return {
    render(stage, vs, rs) {
      switch (stage) {
        case 1: return stageEvidence(rs, vs);
        case 2: return stageVisual(vs);
        case 3: return stageInvestigation(vs);
        default: return stageResult(vs);
      }
    },
  };
}
