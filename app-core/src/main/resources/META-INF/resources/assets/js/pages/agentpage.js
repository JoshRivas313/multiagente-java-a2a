// Ficha interactiva de un agente: identidad, como trabaja (secuencia real Gemma / Java / A2A) y su comunicacion configurable.
// La personalidad es PRESENTACION: los identificadores tecnicos, prompts, herramientas y reglas no se editan desde aqui.
import { api } from '../api.js';
import { el, clear, icon, stateBox } from '../ui.js';
import { IDENTITY, character, displayName } from '../visual/agents.js';
import { OPTIONS, getPrefs, isCustomized } from '../visual/prefs.js';
import { openPrefsEditor, createPreview } from './prefseditor.js';

const BY = { Core: { label: 'Core', cls: 'chip-muted' }, A2A: { label: 'A2A', cls: 'chip-info' }, Gemma: { label: 'Gemma', cls: 'chip-agent' }, Java: { label: 'Java', cls: 'chip-muted' }, 'Gemma + Java': { label: 'Gemma + Java', cls: 'chip-agent' } };
const FLOW = {
  'visual-agent': [
    { icon: 'upload', title: 'Recibe la evidencia de Core', by: 'Core' }, { icon: 'eye', title: 'Gemma interpreta', by: 'Gemma' },
    { icon: 'shield', title: 'Java valida', by: 'Java' }, { icon: 'arrow', title: 'Entrega el resultado a Core', by: 'Core' }],
  'investigator-agent': [
    { icon: 'radar', title: 'Recibe la tarea de Core', by: 'Core' }, { icon: 'search', title: 'Selecciona herramientas', by: 'Gemma' },
    { icon: 'bolt', title: 'Java verifica', by: 'Java' }, { icon: 'arrow', title: 'Devuelve hallazgos a Core', by: 'Core' }],
  'auditor-agent': [
    { icon: 'file', title: 'Recibe hallazgos', by: 'A2A' }, { icon: 'alert', title: 'Evalúa contradicciones', by: 'Gemma + Java' },
    { icon: 'shield', title: 'Aplica reglas', by: 'Java' }, { icon: 'check', title: 'Acepta o solicita nuevas verificaciones', by: 'A2A' }],
};

export async function renderAgent(root, id) {
  const idn = IDENTITY[id];
  if (!idn) {
    root.append(stateBox('error', 'No existe ese agente', 'Vuelve al inicio para ver al equipo.', el('a', { href: '#/', class: 'btn btn-ghost mt-4' }, 'Volver al inicio')));
    return null;
  }
  let available = null;       // se completa con el dato real de /api/agents
  const content = el('div', { class: 'space-y-4', 'data-agent': id });
  root.append(content);

  function build(pulse = false) {
    const prefs = getPrefs(id);
    const state = available === false ? 'unavailable' : 'working';   // "working" solo anima el visor / radar / escudo del personaje
    const edit = () => openPrefsEditor(id, { onSave: () => build(true) });
    const preview = createPreview(id);
    preview.update(prefs);
    const avail = el('span', { class: `chip ${available === null ? 'chip-muted' : available ? 'chip-ok' : 'chip-bad'}`, text: available === null ? 'Comprobando…' : available ? 'Disponible' : 'No disponible' });
    const row = (label, value) => el('div', { class: 'pref-row' }, el('dt', { text: label }), el('dd', { text: value }));

    clear(content).append(
      el('a', { href: '#/', class: 'text-base font-semibold text-muted hover:text-ink' }, '← Inicio'),
      // A. identidad
      el('section', { class: 'agent-hero', 'aria-label': 'Identidad del agente' },
        el('div', { class: `agent-hero-char ${pulse ? 'pref-pulse' : ''}` }, character(id, { state, size: 220 })),
        el('div', { class: 'min-w-0 flex-1' },
          el('p', { class: 'kicker', text: idn.focus }),
          el('h1', { class: 'text-5xl font-black tracking-tight', text: displayName(id) }),
          el('p', { class: 'mt-3 text-2xl font-semibold italic', text: `“${idn.quote}”` }),
          el('div', { class: 'mt-4 flex flex-wrap items-center gap-3' }, avail,
            el('button', { type: 'button', class: 'btn btn-primary', onclick: edit }, icon('refresh', 'h-5 w-5'), 'Configurar comportamiento')))),
      // B. como trabaja
      el('section', { class: 'panel', 'aria-label': 'Cómo trabaja' }, el('h2', { class: 'panel-title', text: 'Cómo trabaja' }),
        el('ol', { class: 'flow' }, FLOW[id].map((s, i) => [
          i ? el('li', { class: 'flow-link', 'aria-hidden': 'true', text: '→' }) : null,
          el('li', { class: 'flow-step' }, el('span', { class: 'flow-icon' }, icon(s.icon, 'h-6 w-6')), el('span', { class: 'text-lg font-bold leading-tight', text: s.title }),
            el('span', { class: `chip ${BY[s.by].cls}`, text: BY[s.by].label })),
        ]).flat()),
        el('p', { class: 'mt-3 text-base', text: idn.decides }),
        el('details', { class: 'mt-3 rounded-xl border border-line p-3' }, el('summary', { class: 'cursor-pointer font-semibold', text: 'Capacidades técnicas (solo lectura)' }),
          el('ul', { class: 'mt-2 list-disc space-y-1 pl-5 text-base' }, idn.works.map((t) => el('li', { text: t }))),
          el('p', { class: 'mt-2 text-sm text-muted', text: 'Los prompts de Gemma, las herramientas Java, las reglas de riesgo y auditoría, los límites de ReAct y los identificadores A2A no se editan desde aquí.' }))),
      // C. comportamiento y comunicacion
      el('section', { class: 'panel', 'aria-label': 'Comportamiento y comunicación' },
        el('div', { class: 'mb-2 flex flex-wrap items-center justify-between gap-2' }, el('h2', { class: 'panel-title !mb-0', text: 'Comportamiento y comunicación' }),
          el('button', { type: 'button', class: 'btn btn-ghost', onclick: edit }, 'Editar presentación')),
        el('div', { class: 'grid gap-4 lg:grid-cols-[1fr_1.4fr]' },
          el('dl', { class: 'space-y-2' }, row('Estilo', OPTIONS.style[prefs.style]), row('Nivel de detalle', OPTIONS.detail[prefs.detail]), row('Tono', OPTIONS.tone[prefs.tone]),
            row('Nombre visible', prefs.name), isCustomized(id) ? el('p', { class: 'text-sm text-muted', text: 'Personalizado en este navegador.' }) : el('p', { class: 'text-sm text-muted', text: 'Valores predeterminados.' })),
          el('div', {}, el('p', { class: 'kicker mb-1', text: 'Ejemplo de mensaje' }), preview.el)),
        el('p', { class: 'mt-3 text-sm text-muted', text: 'Solo cambia cómo se presentan los eventos; no cambia el razonamiento, las decisiones ni los mensajes originales A2A.' })));
  }

  build();
  try {
    const agents = await api.agents();
    const a = agents.find((x) => x.id === id);
    available = a ? Boolean(a.available) : false;
  } catch (e) {
    available = false;
  }
  build();
  return null;
}
