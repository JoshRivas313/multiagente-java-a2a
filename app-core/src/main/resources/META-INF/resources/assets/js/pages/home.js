// Inicio: presentacion (hero), equipo de investigacion con disponibilidad real y lista de investigaciones.
// Las animaciones del hero son decorativas y no representan tareas A2A ejecutadas; el flujo real se ve en la etapa 3.
import { api } from '../api.js';
import { el, clear, icon, stateBox, skeleton, toast, confirmDialog, riskChip, CASE_STATUS, fmtDateTime } from '../ui.js';
import { IDENTITY, character, displayName } from '../visual/agents.js';

const TEAM = Object.keys(IDENTITY);
const VISIBLE_CASES = 5;

export async function renderHome(root) {
  const slots = new Map();      // id de agente -> { chip, slot, card }
  const availability = el('span', { class: 'chip chip-muted', 'aria-live': 'polite', text: 'Comprobando agentes…' });
  const casesBox = el('div', { class: 'space-y-2' }, skeleton(3));
  const casesCount = el('span', { class: 'text-base text-muted' });

  // ---- hero: mensaje a la izquierda, equipo a la derecha
  const heroAgent = (id) => {
    const idn = IDENTITY[id];
    return el('div', { class: 'hero-agent', 'data-agent': id }, character(id, { state: 'idle', size: 150 }), el('span', { class: 'hero-pill', text: displayName(id) }));
  };
  const arcs = (() => {
    const NS = 'http://www.w3.org/2000/svg';
    const svg = document.createElementNS(NS, 'svg');
    svg.setAttribute('viewBox', '0 0 600 60');
    svg.setAttribute('preserveAspectRatio', 'none');
    svg.setAttribute('class', 'hero-arcs');
    svg.setAttribute('aria-hidden', 'true');
    svg.innerHTML = '<defs><marker id="hero-arrow" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse"><path d="M0 0 L10 5 L0 10 z" fill="currentColor"/></marker></defs>'
      + '<path d="M 215 38 C 120 38, 70 34, 62 6" marker-end="url(#hero-arrow)"/><path d="M 385 38 C 480 38, 530 34, 538 6" marker-end="url(#hero-arrow)"/>';
    return svg;
  })();
  const hero = el('section', { class: 'hero', 'aria-label': 'Presentación de Rastro' },
    el('div', { class: 'hero-copy' },
      el('p', { class: 'kicker', text: 'Investigación digital con agentes de IA' }),
      el('h1', { class: 'hero-title' }, '¿Te llegó un mensaje sospechoso? ', el('span', { class: 'hero-mark', text: 'Sigue el rastro.' })),
      el('p', { class: 'hero-lead', text: 'Tres agentes trabajan en equipo para analizar mensajes, contrastar evidencias y detectar posibles engaños.' }),
      el('a', { href: '#/new', class: 'btn btn-primary hero-cta' }, icon('search', 'h-6 w-6'), 'Iniciar investigación', icon('arrow', 'h-5 w-5'))),
    el('div', { class: 'hero-stage' },
      el('span', { class: 'hero-ring', 'aria-hidden': 'true' }),
      el('div', { class: 'hero-chars' }, TEAM.map(heroAgent)),
      el('div', { class: 'hero-a2a' }, arcs, el('span', { class: 'hero-a2a-pill' }, icon('refresh', 'h-5 w-5 text-primary'), 'Equipo en colaboración'))));

  // ---- equipo
  const team = el('ul', { class: 'team-grid' }, TEAM.map((id) => {
    const idn = IDENTITY[id];
    const chip = el('span', { class: 'chip chip-muted', text: 'Comprobando…' });
    const tag = el('span', { class: 'chip chip-muted hidden' });
    const slot = el('span', { class: 'shrink-0' }, character(id, { state: 'idle', size: 104 }));
    const card = el('li', { class: 'team-card', 'data-agent': id }, slot,
      el('div', { class: 'min-w-0' },
        el('h3', { class: 'text-2xl font-extrabold leading-none', text: displayName(id) }),
        el('span', { class: 'team-tag', text: idn.tagline }),
        el('p', { class: 'mt-1 text-base', text: idn.blurb }),
        el('div', { class: 'mt-2 flex flex-wrap items-center gap-3' }, chip, tag, el('a', { href: `#/agent/${id}`, class: 'team-link', 'aria-label': `Ver la ficha de ${displayName(id)}` }, 'Ver ficha →'))));
    slots.set(id, { chip, tag, slot, card });
    return card;
  }));
  const teamPanel = el('section', { class: 'panel', 'aria-labelledby': 'team-title' },
    el('div', { class: 'mb-3 flex flex-wrap items-center justify-between gap-2' }, el('h2', { id: 'team-title', class: 'text-2xl font-extrabold', text: 'Conoce a tu equipo de investigación' }), availability), team);

  // ---- investigaciones
  const casesPanel = el('section', { class: 'panel', 'aria-labelledby': 'cases-title' },
    el('div', { class: 'mb-3 flex flex-wrap items-center justify-between gap-2' }, el('h2', { id: 'cases-title', class: 'text-2xl font-extrabold', text: 'Tus investigaciones' }), casesCount), casesBox);

  root.append(el('div', { class: 'space-y-5' }, hero, teamPanel, casesPanel));

  loadAvailability(slots, availability);
  loadCases(casesBox, casesCount, false);
  const timer = setInterval(() => loadAvailability(slots, availability), 20000);
  return () => clearInterval(timer);
}

/** Solo disponibilidad real: puertos, endpoints y Agent Cards estan en el Inspector A2A de cada caso. */
async function loadAvailability(slots, summary) {
  const paint = (id, ok, text) => {
    const s = slots.get(id);
    if (!s) return;
    s.chip.className = `chip ${ok ? 'chip-ok' : 'chip-bad'}`;
    clear(s.chip).append(el('span', { class: `inline-block h-2 w-2 rounded-full bg-current ${ok ? 'live-dot' : ''}`, 'aria-hidden': 'true' }), text);
    const state = ok ? 'idle' : 'unavailable';
    if (s.slot.firstChild && s.slot.firstChild.dataset.state !== state) clear(s.slot).append(character(id, { state, size: 104 }));
  };
  try {
    const agents = await api.agents();
    agents.forEach((a) => {
      paint(a.id, a.available, a.available ? 'Disponible' : 'No disponible');
      const s = slots.get(a.id);
      if (s && s.tag) { s.tag.textContent = a.transport === 'LOCAL' ? 'Capacidad interna' : 'Agente A2A'; s.tag.classList.remove('hidden'); }
    });
    const up = agents.filter((a) => a.available).length;
    summary.className = `chip ${up === agents.length && up > 0 ? 'chip-ok' : up > 0 ? 'chip-warn' : 'chip-bad'}`;
    clear(summary).append(el('span', { class: 'inline-block h-2 w-2 rounded-full bg-current', 'aria-hidden': 'true' }), `${up} ${up === 1 ? 'agente disponible' : 'agentes disponibles'}`);
  } catch (e) {
    slots.forEach((_, id) => paint(id, false, 'Sin respuesta'));
    summary.className = 'chip chip-bad';
    summary.textContent = 'Sin conexión con los agentes';
  }
}

/** Menu secundario accesible (boton de tres puntos): se cierra con Esc o al hacer clic fuera. */
function caseMenu(c, running, onDelete) {
  const btn = el('button', { type: 'button', class: 'kebab', 'aria-haspopup': 'menu', 'aria-expanded': 'false', 'aria-label': `Más acciones: ${c.title}` }, '⋯');
  const item = el('button', { type: 'button', role: 'menuitem', class: 'menu-item', disabled: running || null, title: running ? 'Espera a que termine la investigación' : null,
    onclick: () => { close(); onDelete(); } }, icon('cross', 'h-4 w-4'), 'Eliminar');
  const menu = el('div', { class: 'menu hidden', role: 'menu', 'aria-label': `Acciones de ${c.title}` }, item);
  const wrap = el('div', { class: 'relative' }, btn, menu);
  const outside = (e) => { if (!wrap.contains(e.target)) close(); };
  const esc = (e) => { if (e.key === 'Escape') { close(); btn.focus(); } };
  function close() {
    menu.classList.add('hidden');
    btn.setAttribute('aria-expanded', 'false');
    document.removeEventListener('click', outside);
    document.removeEventListener('keydown', esc);
  }
  btn.addEventListener('click', () => {
    if (!menu.classList.contains('hidden')) { close(); return; }
    menu.classList.remove('hidden');
    btn.setAttribute('aria-expanded', 'true');
    setTimeout(() => { document.addEventListener('click', outside); document.addEventListener('keydown', esc); }, 0);
    if (!item.disabled) item.focus();
  });
  return wrap;
}

async function loadCases(box, countEl, showAll) {
  try {
    const cases = await api.cases();
    clear(box);
    countEl.textContent = cases.length ? `${cases.length} ${cases.length === 1 ? 'investigación' : 'investigaciones'}` : '';
    if (!cases.length) {
      box.append(stateBox('empty', 'Todavía no hay investigaciones', 'Crea la primera para ver a los agentes trabajar.'));
      return;
    }
    const shown = showAll ? cases : cases.slice(0, VISIBLE_CASES);
    shown.forEach((c) => {
      const s = CASE_STATUS[c.status] || CASE_STATUS.OPEN;
      const running = c.status === 'INVESTIGATING';
      // El riesgo de cada caso terminado permite elegir de un vistazo (se completa al llegar el reporte; si falla, no se muestra nada).
      const riskSlot = el('span', { class: 'shrink-0' });
      if (c.status === 'COMPLETED' || c.status === 'PARTIAL') {
        api.caseReport(c.id).then((r) => { if (r.latest && r.latest.overallRisk) riskSlot.append(riskChip(r.latest.overallRisk)); }).catch(() => {});
      }
      box.append(el('div', { class: 'case-row' },
        el('span', { class: 'case-icon', 'aria-hidden': 'true' }, icon('file', 'h-6 w-6')),
        el('div', { class: 'min-w-0 flex-1' }, el('p', { class: 'truncate text-lg font-bold', title: c.title, text: c.title }), el('p', { class: 'text-sm text-muted', text: `Actualizado ${fmtDateTime(c.updatedAt)}` })),
        riskSlot,
        el('span', { class: `chip ${s.cls}` }, s.label),
        el('a', { href: `#/case/${c.id}`, class: 'btn btn-primary !min-h-0 !px-5 !py-2', 'aria-label': `Abrir la investigación ${c.title}` }, 'Abrir', icon('arrow', 'h-4 w-4')),
        caseMenu(c, running, async () => {
          const ok = await confirmDialog({ title: 'Eliminar investigación', message: `Se eliminará «${c.title}» con su evidencia, hallazgos e historial. No se puede deshacer.` });
          if (!ok) return;
          try { await api.deleteCase(c.id); toast('Investigación eliminada.', 'ok'); loadCases(box, countEl, showAll); } catch (e) { toast(e.message, 'error'); }
        })));
    });
    if (cases.length > VISIBLE_CASES) {
      box.append(el('button', { type: 'button', class: 'btn btn-ghost !min-h-0 !px-4 !py-2', 'aria-expanded': String(showAll), onclick: () => loadCases(box, countEl, !showAll) },
        showAll ? 'Ver menos' : `Ver todas (${cases.length})`));
    }
  } catch (e) {
    clear(box).append(stateBox('error', 'No se pudieron cargar las investigaciones', e.message));
  }
}
