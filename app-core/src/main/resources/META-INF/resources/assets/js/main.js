import { initTheme } from './theme.js';
import { clear, icon } from './ui.js';
import { renderHome } from './pages/home.js';
import { renderNewCase } from './pages/newcase.js';
import { renderStagePage } from './pages/stagepage.js';
import { renderFinding } from './pages/finding.js';
import { renderAgent } from './pages/agentpage.js';

const app = document.getElementById('main');
let cleanup = null;

const routes = [
  { re: /^#?\/?$/, nav: 'home', render: () => renderHome(app) },
  { re: /^#\/new$/, nav: 'new', render: () => renderNewCase(app) },
  { re: /^#\/agent\/([\w-]+)$/, nav: null, render: (m) => renderAgent(app, m[1]) },
  { re: /^#\/case\/([\w-]+)$/, nav: null, render: (m) => renderStagePage(app, m[1]) },
  { re: /^#\/case\/([\w-]+)\/finding\/([\w-]+)$/, nav: null, render: (m) => renderFinding(app, m[1], m[2]) },
];

async function route() {
  if (typeof cleanup === 'function') {
    try { cleanup(); } catch (e) { /* ignorar */ }
    cleanup = null;
  }
  const hash = location.hash || '#/';
  const match = routes.map((r) => ({ r, m: hash.match(r.re) })).find((x) => x.m);
  document.querySelectorAll('[data-nav]').forEach((a) => {
    const active = match && match.r.nav === a.dataset.nav;
    if (active) a.setAttribute('aria-current', 'page'); else a.removeAttribute('aria-current');
  });
  clear(app);
  if (!match) {
    app.textContent = 'Página no encontrada.';
    return;
  }
  cleanup = await match.r.render(match.m);
  window.scrollTo({ top: 0 });
  app.focus({ preventScroll: true });
}

document.getElementById('brand-mark').append(icon('radar', 'h-5 w-5'));
initTheme();
window.addEventListener('hashchange', route);
route();
