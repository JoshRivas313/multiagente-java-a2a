// Vista ampliada de una evidencia sin salir de la investigacion (dialogo nativo: Esc, foco y fondo inerte incluidos).
// Imagenes: zoom y contenido completo sin recortes. Texto: se lee el contenido real. PDF: se abre el archivo original.
import { el, icon, fmtBytes } from '../ui.js';

/** Etiqueta corta del tipo de archivo a partir del MIME real que valido el backend. */
export function typeLabel(e) {
  const m = (e.mimeType || '').toLowerCase();
  if (m === 'image/png') return 'PNG';
  if (m === 'image/jpeg') return 'JPEG';
  if (m === 'application/pdf') return 'PDF';
  if (m.startsWith('text/')) return 'Texto';
  return e.kind || 'Archivo';
}

export function openEvidenceViewer(e, { title = null, description = null } = {}) {
  const dlg = el('dialog', { class: 'viewer', 'aria-label': `Evidencia: ${title || e.name}` });
  const body = el('div', { class: 'viewer-body' });
  let img = null;
  let zoom = 1;
  const zoomLabel = el('span', { class: 'min-w-[3.5rem] text-center text-sm font-semibold', 'aria-live': 'polite', text: '100 %' });
  const setZoom = (z) => {
    zoom = Math.min(4, Math.max(0.5, z));
    zoomLabel.textContent = `${Math.round(zoom * 100)} %`;
    if (!img) return;
    img.classList.toggle('fit', zoom === 1);
    img.style.width = zoom === 1 ? '' : `${zoom * 100}%`;
  };
  const ctl = (label, aria, fn) => el('button', { type: 'button', class: 'btn btn-ghost !min-h-0 !px-3 !py-1.5', 'aria-label': aria, onclick: fn }, label);
  const isImage = e.kind === 'IMAGE';

  if (isImage) {
    img = el('img', { src: e.contentUrl, alt: `Evidencia completa: ${title || e.name}`, class: 'viewer-img fit' });
    img.addEventListener('error', () => { body.replaceChildren(el('p', { class: 'viewer-msg', role: 'alert', text: 'No se pudo cargar la imagen original.' })); });
    body.append(img);
  } else if (e.mimeType === 'application/pdf') {
    body.append(el('div', { class: 'viewer-msg' }, icon('file', 'mx-auto h-12 w-12 text-primary'), el('p', { class: 'mt-2 text-lg font-bold', text: e.name }),
      el('a', { class: 'btn btn-primary mt-4', href: e.contentUrl, target: '_blank', rel: 'noopener' }, 'Abrir el PDF original')));
  } else {
    const pre = el('pre', { class: 'viewer-text', text: 'Cargando…' });
    body.append(pre);
    fetch(e.contentUrl).then((r) => (r.ok ? r.text() : Promise.reject(new Error('sin respuesta')))).then((t) => { pre.textContent = t; })
      .catch(() => { pre.replaceWith(el('p', { class: 'viewer-msg', role: 'alert', text: 'No se pudo leer el contenido del archivo.' })); });
  }

  const close = el('button', { type: 'button', class: 'btn btn-primary !min-h-0 !px-4 !py-1.5', autofocus: true, onclick: () => dlg.close() }, 'Cerrar');
  dlg.append(
    el('header', { class: 'viewer-head' },
      el('div', { class: 'min-w-0' }, el('h3', { class: 'truncate text-lg font-extrabold', title: title || e.name, text: title || e.name }),
        el('p', { class: 'text-sm text-muted', text: `${e.name} · ${typeLabel(e)} · ${fmtBytes(e.sizeBytes)}` }),
        description ? el('p', { class: 'mt-0.5 text-sm', text: description }) : null),
      el('div', { class: 'flex flex-wrap items-center gap-2' },
        isImage ? [ctl('−', 'Alejar', () => setZoom(zoom - 0.25)), zoomLabel, ctl('+', 'Ampliar', () => setZoom(zoom + 0.25)), ctl('Ajustar', 'Ajustar a la ventana', () => setZoom(1))] : null, close)),
    body);
  dlg.addEventListener('click', (ev) => { if (ev.target === dlg) dlg.close(); });
  dlg.addEventListener('close', () => dlg.remove());
  document.body.append(dlg);
  dlg.showModal();
}
