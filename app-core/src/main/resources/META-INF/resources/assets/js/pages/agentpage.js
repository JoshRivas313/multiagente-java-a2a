// Ficha de un agente: personalidad (solo presentacion), que hace y como trabaja de verdad. Los ids tecnicos no cambian.
import { api } from '../api.js';
import { el, icon, stateBox } from '../ui.js';
import { IDENTITY, character } from '../visual/agents.js';
import { VOICE_SAMPLES } from '../visual/voice.js';

export async function renderAgent(root, id) {
  const idn = IDENTITY[id];
  if (!idn) {
    root.append(stateBox('error', 'No existe ese agente', 'Vuelve al inicio para ver al equipo.', el('a', { href: '#/', class: 'btn btn-ghost mt-4' }, 'Volver al inicio')));
    return null;
  }
  const slot = el('div', { class: 'agent-hero-char' }, character(id, { state: 'idle', size: 220 }));
  const avail = el('span', { class: 'chip chip-muted', text: 'Comprobando…' });
  const list = (items) => el('ul', { class: 'list-disc space-y-1 pl-5 text-lg' }, items.map((t) => el('li', { text: t })));
  const section = (title, body) => el('section', { class: 'panel' }, el('h2', { class: 'panel-title', text: title }), body);

  root.append(el('div', { class: 'space-y-4', 'data-agent': id },
    el('a', { href: '#/', class: 'text-base font-semibold text-muted hover:text-ink' }, '← Inicio'),
    el('section', { class: 'agent-hero' }, slot,
      el('div', { class: 'min-w-0' },
        el('p', { class: 'kicker', text: idn.role }),
        el('h1', { class: 'text-5xl font-black tracking-tight', text: idn.name }),
        el('span', { class: 'team-tag !text-xl', text: idn.tagline }),
        el('p', { class: 'mt-3 text-2xl font-semibold italic', text: `“${idn.quote}”` }),
        el('div', { class: 'mt-3 flex flex-wrap items-center gap-2' }, idn.traits.map((t) => el('span', { class: 'chip chip-muted !text-base', text: t })), avail))),
    el('div', { class: 'grid gap-4 lg:grid-cols-2' },
      section('Qué hace', el('p', { class: 'text-lg', text: idn.blurb })),
      section('Quién decide qué', el('p', { class: 'text-lg', text: idn.decides }))),
    el('div', { class: 'grid gap-4 lg:grid-cols-2' },
      section('Cómo trabaja', list(idn.works)),
      section('Cómo habla', el('div', {}, el('ul', { class: 'space-y-2' }, VOICE_SAMPLES[id].map((t) => el('li', { class: 'agent-sample' }, `“${t}”`))),
        el('p', { class: 'mt-3 text-sm text-muted', text: 'Frases de ejemplo de la interfaz: son plantillas sobre eventos reales, no texto generado por el modelo.' }))))));

  try {
    const agents = await api.agents();
    const a = agents.find((x) => x.id === id);
    if (a) {
      avail.className = `chip ${a.available ? 'chip-ok' : 'chip-bad'}`;
      avail.textContent = a.available ? 'Disponible' : 'No disponible';
      if (!a.available) slot.replaceChildren(character(id, { state: 'unavailable', size: 220 }));
    }
  } catch (e) {
    avail.className = 'chip chip-bad';
    avail.textContent = 'Sin respuesta';
  }
  return null;
}
