// Editor de presentacion (UNO solo para los tres agentes) y vista previa. Solo edita como se redactan los eventos en la
// interfaz: nombre visible, estilo, detalle y tono. No toca prompts, herramientas, reglas, limites ni identificadores A2A.
import { api } from '../api.js';
import { el, clear, icon, toast } from '../ui.js';
import { IDENTITY, character } from '../visual/agents.js';
import { OPTIONS, DEFAULTS, allPrefs, getPrefs, savePrefs, resetPrefs, cleanName, normalize, shortName } from '../visual/prefs.js';
import { buildDialogue } from '../visual/dialogue.js';
import { VOICE } from '../visual/voice.js';

let realCase = undefined;   // { title, events } de la ultima investigacion completada, o null si no hay

async function loadRealCase() {
  if (realCase !== undefined) return realCase;
  try {
    const cases = await api.cases();
    const done = cases.find((c) => c.status === 'COMPLETED');
    realCase = done ? { title: done.title, events: await api.history(done.id) } : null;
  } catch (e) {
    realCase = null;
  }
  return realCase;
}

/** Frases de ejemplo con marcadores (N, M): solo muestran el formato cuando no hay ninguna investigacion real. */
function sampleLines(id, draft) {
  const o = { ...draft, nm: (x) => shortName(x, { [id]: draft, ...Object.fromEntries(Object.keys(DEFAULTS).filter((k) => k !== id).map((k) => [k, getPrefs(k)])) }) };
  if (id === 'visual-agent') return VOICE.lumen.done(o, 'N', 'M', null).slice(0, 1);
  if (id === 'investigator-agent') return [VOICE.nexo.ack(o, false)[0], VOICE.nexo.done(o, 'N sospechosas, M sin evidencia suficiente', 0)[0]];
  return [VOICE.argos.contradiction(o, '(texto de la contradicción registrada)')[0], VOICE.argos.needMore(o)[0], VOICE.argos.approved(o, 2, ' Riesgo (nivel real).')[0]];
}

/** Vista previa: usa los eventos de tu ultima investigacion completada; si no existe, muestra el formato con marcadores. */
export function createPreview(id) {
  const box = el('div', { class: 'pref-preview', 'aria-live': 'polite' });
  const note = el('p', { class: 'mt-2 text-sm text-muted' });
  const lines = el('ul', { class: 'space-y-2' });
  box.append(lines, note);
  let drafting = null;
  async function update(draft) {
    drafting = draft;
    const rc = await loadRealCase();
    if (drafting !== draft) return;
    clear(lines);
    let texts;
    if (rc) {
      const merged = { ...allPrefs(), [id]: normalize(id, draft) };
      texts = buildDialogue(rc.events, Infinity, merged).filter((l) => l.who === id && l.kind !== 'tool').slice(0, 3).map((l) => l.text);
      note.textContent = `Vista previa con los eventos de tu investigación «${rc.title}».`;
    }
    if (!texts || !texts.length) {
      texts = sampleLines(id, normalize(id, draft));
      note.textContent = 'Ejemplo de formato con marcadores (N, M): los valores reales llegan de cada investigación.';
    }
    texts.forEach((t) => lines.append(el('li', { class: 'agent-sample', 'data-agent': id, text: t })));
    box.classList.remove('flash'); void box.offsetWidth; box.classList.add('flash');
  }
  return { el: box, update };
}

/** Panel lateral (dialogo nativo) para editar la presentacion de un agente. */
export function openPrefsEditor(id, { onSave } = {}) {
  const idn = IDENTITY[id];
  const start = getPrefs(id);
  let draft = { ...start };
  const dlg = el('dialog', { class: 'drawer', 'aria-label': `Configurar comportamiento de ${start.name}`, 'data-agent': id });
  const preview = createPreview(id);
  const err = el('p', { class: 'hidden text-sm font-semibold text-bad', role: 'alert' });

  const nameInput = el('input', { class: 'field', id: 'pref-name', maxlength: '16', value: draft.name, autocomplete: 'off', 'aria-describedby': 'pref-name-help' });
  nameInput.addEventListener('input', () => {
    const ok = cleanName(nameInput.value);
    err.classList.toggle('hidden', Boolean(ok) || nameInput.value === '');
    err.textContent = 'Usa de 1 a 16 letras, números, espacios o guiones.';
    if (ok) { draft = { ...draft, name: ok }; preview.update(draft); }
  });

  const group = (key, legend, help) => el('fieldset', { class: 'pref-group' }, el('legend', { class: 'pref-legend', text: legend }),
    ...Object.entries(OPTIONS[key]).map(([value, label]) => {
      const rid = `pref-${key}-${value}`;
      const input = el('input', { type: 'radio', name: `pref-${key}`, id: rid, value, checked: draft[key] === value || null, class: 'sr-only peer' });
      input.addEventListener('change', () => { draft = { ...draft, [key]: value }; preview.update(draft); });
      return el('span', { class: 'pref-option' }, input, el('label', { for: rid, class: 'pref-label', text: label }));
    }), help ? el('p', { class: 'w-full text-sm text-muted', text: help }) : null);

  const save = () => {
    if (!cleanName(nameInput.value)) { err.classList.remove('hidden'); err.textContent = 'Usa de 1 a 16 letras, números, espacios o guiones.'; nameInput.focus(); return; }
    savePrefs(id, { ...draft, name: cleanName(nameInput.value) });
    toast('Presentación guardada en este navegador.', 'ok');
    dlg.close();
    if (onSave) onSave();
  };
  const reset = () => {
    resetPrefs(id);
    toast('Presentación restablecida.', 'ok');
    dlg.close();
    if (onSave) onSave();
  };

  dlg.append(el('form', { class: 'flex h-full flex-col', method: 'dialog', onsubmit: (e) => { e.preventDefault(); save(); } },
    el('header', { class: 'drawer-head' }, character(id, { state: 'idle', size: 56 }),
      el('div', { class: 'min-w-0 flex-1' }, el('h2', { class: 'text-xl font-extrabold', text: 'Configurar comportamiento' }), el('p', { class: 'text-sm text-muted', text: `${idn.role} · solo presentación` })),
      el('button', { type: 'button', class: 'btn btn-ghost !min-h-0 !px-3 !py-1', 'aria-label': 'Cerrar', onclick: () => dlg.close() }, icon('cross', 'h-4 w-4'))),
    el('div', { class: 'drawer-body' },
      el('p', { class: 'rounded-xl border border-line bg-surface2 p-3 text-sm', text: 'Esto cambia solo cómo la interfaz redacta los eventos de este agente. No cambia su razonamiento, sus herramientas ni sus decisiones, ni los mensajes originales A2A.' }),
      el('div', {}, el('label', { for: 'pref-name', class: 'pref-legend', text: 'Nombre visible' }), nameInput,
        el('p', { id: 'pref-name-help', class: 'mt-1 text-sm text-muted', text: `El identificador técnico (${id}) no cambia.` }), err),
      group('style', 'Estilo de comunicación'),
      group('detail', 'Nivel de detalle', 'Detallado añade datos reales que el evento ya trae (modelo, pasos Java, texto de la contradicción, rondas).'),
      group('tone', 'Tono narrativo'),
      el('div', {}, el('p', { class: 'pref-legend', text: 'Vista previa' }), preview.el)),
    el('footer', { class: 'drawer-foot' },
      el('button', { type: 'button', class: 'btn btn-ghost', onclick: reset }, 'Restablecer'),
      el('span', { class: 'flex-1' }),
      el('button', { type: 'button', class: 'btn btn-ghost', onclick: () => dlg.close() }, 'Cancelar'),
      el('button', { type: 'submit', class: 'btn btn-primary' }, 'Guardar'))));
  dlg.addEventListener('click', (ev) => { if (ev.target === dlg) dlg.close(); });
  dlg.addEventListener('close', () => dlg.remove());
  document.body.append(dlg);
  dlg.showModal();
  preview.update(draft);
  nameInput.focus();
}
