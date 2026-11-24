import { api } from '../api.js';
import { el, icon, toast } from '../ui.js';

export async function renderNewCase(root) {
  const error = el('p', { class: 'hidden text-sm font-semibold text-bad', role: 'alert' });
  const title = el('input', { id: 'case-title', class: 'field', maxlength: '120', required: true, placeholder: 'Ej.: SMS de “Banco Andino” pidiendo validar mi cuenta', autocomplete: 'off' });
  const description = el('textarea', { id: 'case-desc', class: 'field min-h-28', maxlength: '2000', placeholder: 'Cuándo y cómo lo recibiste, qué te pidió, si abriste el enlace…' });
  const submit = el('button', { type: 'submit', class: 'btn btn-primary' }, 'Crear y agregar la evidencia', icon('arrow', 'h-4 w-4'));

  const form = el('form', { class: 'card mx-auto max-w-2xl space-y-4', novalidate: true },
    el('div', {}, el('p', { class: 'kicker', text: 'Paso 1 de 2' }), el('h1', { class: 'mt-1 text-2xl font-extrabold', text: 'Nueva investigación' })),
    el('div', {}, el('label', { for: 'case-title', class: 'mb-1 block text-sm font-semibold', text: 'Título del caso' }), title),
    el('div', {}, el('label', { for: 'case-desc', class: 'mb-1 block text-sm font-semibold', text: 'Descripción del incidente (opcional)' }), description),
    error,
    el('div', { class: 'flex justify-end' }, submit));

  form.addEventListener('submit', async (ev) => {
    ev.preventDefault();
    error.classList.add('hidden');
    if (!title.value.trim()) {
      error.textContent = 'Escribe un título para identificar el caso.';
      error.classList.remove('hidden');
      title.focus();
      return;
    }
    submit.disabled = true;
    try {
      const created = await api.createCase(title.value.trim(), description.value.trim());
      toast('Caso creado. Ahora agrega la evidencia (una por investigación).', 'ok');
      location.hash = `#/case/${created.id}`;
    } catch (e) {
      error.textContent = e.message;
      error.classList.remove('hidden');
      submit.disabled = false;
    }
  });
  root.append(form);
  title.focus();
}
