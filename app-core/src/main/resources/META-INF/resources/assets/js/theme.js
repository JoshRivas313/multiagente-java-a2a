import { clear, icon } from './ui.js';

const listeners = new Set();
const META_COLOR = { light: '#F5F8FD', dark: '#0B1220', doom: '#050907' };
// Orden del boton: claro -> oscuro -> Doomsday (modo opcional, solo cambia colores y tipografia) -> claro.
const NEXT = { light: 'dark', dark: 'doom', doom: 'light' };
const ICON = { light: 'moon', dark: 'doom', doom: 'sun' };
const NAME = { light: 'modo claro', dark: 'modo oscuro', doom: 'modo Doomsday' };

export function currentTheme() {
  const t = document.documentElement.getAttribute('data-theme');
  return t === 'dark' || t === 'doom' ? t : 'light';
}

export function onThemeChange(fn) {
  listeners.add(fn);
  return () => listeners.delete(fn);
}

function apply(theme, persist) {
  document.documentElement.setAttribute('data-theme', theme);
  const meta = document.querySelector('meta[name="theme-color"]');
  if (meta) meta.setAttribute('content', META_COLOR[theme] || META_COLOR.light);
  if (persist) {
    try { localStorage.setItem('theme', theme); } catch (e) { /* sin almacenamiento */ }
  }
  paintToggle();
  listeners.forEach((fn) => fn(theme));
}

function paintToggle() {
  const button = document.getElementById('theme-toggle');
  const cur = currentTheme();
  const next = NEXT[cur];
  clear(button).append(icon(ICON[cur], 'h-5 w-5'));
  button.setAttribute('aria-pressed', String(cur !== 'light'));
  button.setAttribute('aria-label', `Tema actual: ${NAME[cur]}. Cambiar a ${NAME[next]}`);
  button.title = `Cambiar a ${NAME[next]}`;
}

export function initTheme() {
  document.getElementById('theme-toggle').addEventListener('click', () => apply(NEXT[currentTheme()], true));
  // Si la persona no eligió manualmente, seguir los cambios del sistema.
  if (window.matchMedia) {
    window.matchMedia('(prefers-color-scheme: dark)').addEventListener('change', (e) => {
      let stored = null;
      try { stored = localStorage.getItem('theme'); } catch (err) { /* ignore */ }
      if (!stored) apply(e.matches ? 'dark' : 'light', false);
    });
  }
  paintToggle();
}
