import { clear, icon } from './ui.js';

const listeners = new Set();

export function currentTheme() {
  return document.documentElement.getAttribute('data-theme') === 'dark' ? 'dark' : 'light';
}

export function onThemeChange(fn) {
  listeners.add(fn);
  return () => listeners.delete(fn);
}

function apply(theme, persist) {
  document.documentElement.setAttribute('data-theme', theme);
  if (persist) {
    try { localStorage.setItem('theme', theme); } catch (e) { /* sin almacenamiento */ }
  }
  paintToggle();
  listeners.forEach((fn) => fn(theme));
}

function paintToggle() {
  const button = document.getElementById('theme-toggle');
  const dark = currentTheme() === 'dark';
  clear(button).append(icon(dark ? 'sun' : 'moon', 'h-5 w-5'));
  button.setAttribute('aria-pressed', String(dark));
  button.setAttribute('aria-label', dark ? 'Cambiar a modo claro' : 'Cambiar a modo oscuro');
  button.title = dark ? 'Modo claro' : 'Modo oscuro';
}

export function initTheme() {
  document.getElementById('theme-toggle').addEventListener('click', () => apply(currentTheme() === 'dark' ? 'light' : 'dark', true));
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
