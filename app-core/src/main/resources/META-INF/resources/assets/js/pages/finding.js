import { api } from '../api.js';
import { el, clear, icon, stateBox, skeleton, statusChip, riskChip, agentBadge, CLAIM_TYPES, fmtDateTime, fmtTime } from '../ui.js';

export async function renderFinding(root, caseId, findingId) {
  root.append(el('a', { href: `#/case/${caseId}`, class: 'text-sm text-muted hover:text-ink' }, '← Volver a la investigación'), el('div', { class: 'mt-4' }, skeleton(5)));
  let detail;
  try {
    detail = await api.finding(caseId, findingId);
  } catch (e) {
    clear(root).append(stateBox('error', 'No se pudo cargar el hallazgo', e.message, el('a', { href: `#/case/${caseId}`, class: 'btn btn-ghost mt-4' }, 'Volver')));
    return;
  }
  const f = detail.finding;
  clear(root).append(
    el('a', { href: `#/case/${caseId}`, class: 'text-sm text-muted hover:text-ink' }, '← Volver a la investigación'),
    el('header', { class: 'mt-3' },
      el('p', { class: 'kicker', text: CLAIM_TYPES[f.claimType] || f.claimType }),
      el('h1', { class: 'mt-1 break-words text-2xl font-extrabold', text: f.claim }),
      el('div', { class: 'mt-3 flex flex-wrap items-center gap-2' }, statusChip(f.status), riskChip(f.risk), agentBadge(f.agent),
        el('span', { class: 'text-xs text-muted', text: `Analizado ${fmtDateTime(f.analyzedAt)} · ronda ${f.round}` }),
        f.superseded ? el('span', { class: 'chip chip-muted', text: 'Versión reemplazada' }) : null)),
    el('div', { class: 'mt-5 grid gap-5 lg:grid-cols-2' },
      el('div', { class: 'space-y-5' },
        el('section', { class: 'card' }, el('h2', { class: 'text-lg font-bold', text: 'Explicación' }), el('p', { class: 'mt-2 text-sm leading-relaxed', text: f.explanation }),
          f.limitations.length ? el('div', { class: 'mt-4' }, el('p', { class: 'kicker', text: 'Limitaciones e incertidumbre' }),
            el('ul', { class: 'mt-2 list-disc space-y-1 pl-5 text-sm text-muted' }, f.limitations.map((l) => el('li', { text: l })))) : null),
        el('section', { class: 'card' }, el('h2', { class: 'text-lg font-bold', text: 'Fuentes consultadas' }),
          f.sources.length === 0 ? el('p', { class: 'mt-2 text-sm text-muted', text: 'No se consultó ninguna fuente para esta afirmación.' })
            : el('ul', { class: 'mt-2 space-y-2' }, f.sources.map((s) => el('li', { class: 'rounded-xl border border-line p-3 text-sm' },
              el('p', { class: 'font-semibold', text: s.name }), el('p', { class: 'font-mono text-xs text-muted', text: s.sourceId }),
              s.detail ? el('p', { class: 'mt-1 text-muted', text: s.detail }) : null)))),
        detail.evidence ? evidenceCard(detail.evidence) : null),
      el('div', { class: 'space-y-5' },
        el('section', { class: 'card' }, el('h2', { class: 'text-lg font-bold', text: 'Verificaciones realizadas (herramientas)' }),
          f.verifications.length === 0 ? el('p', { class: 'mt-2 text-sm text-muted', text: 'Sin verificaciones registradas.' })
            : el('div', { class: 'mt-2 overflow-x-auto' }, el('table', { class: 'w-full min-w-[28rem] text-left text-sm' },
              el('caption', { class: 'sr-only', text: 'Llamadas a herramientas del investigador' }),
              el('thead', { class: 'text-xs uppercase tracking-wide text-muted' }, el('tr', {}, ['Hora', 'Herramienta', 'Entrada', 'Resultado'].map((h) => el('th', { scope: 'col', class: 'py-2 pr-3', text: h })))),
              el('tbody', { class: 'divide-y divide-line' }, f.verifications.map((v) => el('tr', {},
                el('td', { class: 'py-2 pr-3 font-mono text-xs', text: fmtTime(v.at) }),
                el('td', { class: 'py-2 pr-3 font-mono text-xs', text: v.tool }),
                el('td', { class: 'max-w-[10rem] break-all py-2 pr-3 text-xs', text: v.input || '' }),
                el('td', { class: 'py-2 text-xs' }, el('span', { class: v.success ? 'text-ink' : 'font-semibold text-bad', text: v.outcome + (v.detail ? ` (${v.detail})` : '') })))))))),
        el('section', { class: 'card' }, el('h2', { class: 'text-lg font-bold', text: 'Historial de esta afirmación' }),
          el('ol', { class: 'tl-line ml-2 mt-3 space-y-3 pl-4' }, detail.versions.map((v) => el('li', { class: 'relative' },
            el('span', { class: 'absolute -left-[23px] top-2 h-2.5 w-2.5 rounded-full bg-primary ring-4 ring-surface', 'aria-hidden': 'true' }),
            el('div', { class: `rounded-xl border p-3 ${v.id === f.id ? 'border-primary' : 'border-line'}` },
              el('div', { class: 'flex flex-wrap items-center gap-1.5' }, statusChip(v.status), riskChip(v.risk), el('span', { class: 'text-xs text-muted', text: `Ronda ${v.round} · ${fmtDateTime(v.analyzedAt)}` })),
              el('p', { class: 'mt-1.5 text-sm text-muted', text: v.explanation }),
              v.superseded ? el('p', { class: 'mt-1 text-xs text-muted', text: 'Reemplazada por una verificación posterior.' }) : null))))))));
}

function evidenceCard(e) {
  return el('section', { class: 'card' }, el('h2', { class: 'text-lg font-bold', text: 'Evidencia relacionada' }),
    el('div', { class: 'mt-3 flex gap-3' },
      e.kind === 'IMAGE' ? el('a', { href: e.contentUrl, target: '_blank', rel: 'noopener' }, el('img', { src: e.contentUrl, alt: `Vista previa de ${e.name}`, class: 'h-28 w-28 rounded-lg border border-line object-cover' }))
        : el('span', { class: 'grid h-28 w-28 place-items-center rounded-lg border border-line bg-surface2 text-primary' }, icon('file', 'h-8 w-8')),
      el('div', { class: 'min-w-0' }, el('p', { class: 'break-words font-semibold', text: e.name }), el('p', { class: 'text-xs text-muted', text: `${e.kind} · sha256 ${e.sha256.slice(0, 16)}…` }),
        e.textPreview ? el('p', { class: 'mt-2 text-sm text-muted', text: e.textPreview }) : null)));
}
